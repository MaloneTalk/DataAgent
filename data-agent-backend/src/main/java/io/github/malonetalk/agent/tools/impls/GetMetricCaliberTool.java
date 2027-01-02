/*
 * Copyright (C) 2026 github.com/MaloneTalk
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 * limitations under the License.
 */
package io.github.malonetalk.agent.tools.impls;

import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;
import io.github.malonetalk.agent.tools.ToolDatasourceResolver;
import io.github.malonetalk.agent.tools.ToolResultBoConverter;
import io.github.malonetalk.annotation.CliTool;
import io.github.malonetalk.annotation.RequirePermission;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.ToolResultBo;
import io.github.malonetalk.model.converter.MetricSearchConverter;
import io.github.malonetalk.service.metric.MetricClarificationService;
import io.github.malonetalk.service.metric.MetricQueryService;
import io.github.malonetalk.spi.DataAgentTool;
import java.util.List;
import java.util.Optional;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@AllArgsConstructor
public class GetMetricCaliberTool implements DataAgentTool {

    private final MetricClarificationService clarification;
    private final MetricQueryService queries;
    private final ToolDatasourceResolver datasourceResolver;

    private static final String DESCRIPTION =
            """
            用 targets 逐项传最终指标的完整名称、别名或 key，保留“7日留存率”等限定，排除查询日期、分组和筛选条件。已知单个 key 可用 metric_key。省略检索条件浏览目录。
            仅整批 RESOLVED 后核对口径和单位，将 items 的 metricKey 交给 query_metrics。按需传 dimension_hints 查同表维度，未命中用 get_table_schema 核对。
            PARTIAL 或 NOT_FOUND 时核对 targets 各项和 suggestions，用户接受替代后保留其他目标整批重查。AMBIGUOUS 时请用户选择当前组，带选定的 metric_key 和原顺序的 targets 重读。
            REREAD_REQUIRED 用 confirmedMetricKey 重读。restartRequired=true 用原目标重查并省略 metric_key。CANCEL_REQUIRED 或候选不符时先征求用户取消意愿。
            """;

    @CliTool(
            description =
                    DESCRIPTION
                            + "用户选定后在同一会话调用 confirm_metric_choice，传当前组 choiceId 作为 choice_id 和所选"
                            + " metric_key，再重读。用户同意取消后向同一工具传当前 choice_id 和 cancel=true，省略"
                            + " metric_key。")
    @RequirePermission(value = PermissionEnum.SEMANTIC_METRIC_READ, userId = "#ctx.userId()")
    @Tool(
            name = "get_metric_caliber",
            converter = ToolResultBoConverter.class,
            description = DESCRIPTION + "用 ask_user 展示候选或征求取消意愿。用户选定后重读。")
    public ToolResultBo getMetricCaliber(
            @ToolParam(
                            name = "datasource_id",
                            description = "数据源ID；仅当本会话恰有一个可用数据源时可以省略。",
                            required = false)
                    Integer datasourceId,
            @Deprecated
                    @ToolParam(
                            name = "hint",
                            description = "单个指标的完整名称、别名或 key，最多 4096 字符。不要传问题原句。",
                            required = false)
                    String hint,
            @ToolParam(
                            name = "targets",
                            description =
                                    "1 至 32 个不重复的目标名称、别名或完整 key，合计最多 4096 字符。仅确认后重读时同时传"
                                            + " metric_key。",
                            required = false)
                    List<String> targets,
            @ToolParam(
                            name = "dimension_hints",
                            description = "按需检索的同表维度名称或字段名，1 至 32 个，合计最多 4096 字符，不参与指标匹配。",
                            required = false)
                    List<String> dimensionHints,
            @ToolParam(
                            name = "metric_key",
                            description = "数据源内唯一指标 key，仅精确匹配。仅确认后重读时可同时提供 targets。",
                            required = false)
                    String metricKey,
            @Deprecated
                    @ToolParam(name = "page", description = "仅浏览目录时使用，页码从 1 开始。", required = false)
                    Integer page,
            @ToolParam(
                            name = "cursor",
                            description = "仅目录续查时传上一页的 nextCursor，省略检索条件。",
                            required = false)
                    String cursor,
            ToolCallContext ctx) {
        if ((metricKey != null || hint != null || targets != null || dimensionHints != null)
                && (page != null || cursor != null))
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("分页参数仅用于浏览指标目录")
                    .toException();
        var id = datasourceResolver.resolveId(ctx, datasourceId);
        if (metricKey == null && hint == null && targets == null && dimensionHints == null) {
            return queries.catalog(id, ctx, Optional.ofNullable(page), Optional.ofNullable(cursor));
        }
        return clarification.lookup(
                ctx,
                id,
                Optional.ofNullable(metricKey),
                MetricSearchConverter.search(hint, targets, dimensionHints));
    }
}
