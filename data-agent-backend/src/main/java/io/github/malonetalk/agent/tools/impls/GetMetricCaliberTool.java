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
import io.github.malonetalk.service.metric.MetricClarificationService;
import io.github.malonetalk.service.metric.MetricQueryService;
import io.github.malonetalk.service.permission.PermissionService;
import io.github.malonetalk.spi.DataAgentTool;
import java.util.Optional;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@AllArgsConstructor
public class GetMetricCaliberTool implements DataAgentTool {

    private final PermissionService permissions;

    private final MetricClarificationService clarification;
    private final MetricQueryService queries;
    private final ToolDatasourceResolver datasourceResolver;

    private static final String DESCRIPTION =
            """
            按名称、别名、完整 key 或原问题检索。items 提供指标 key、来源表及可用的说明摘要、计算类型和共同时间字段，按 sourceTable 从 dimensionsByTable 获取可见分组维度。省略 metric_key 和 hint 浏览目录。
            RESOLVED 可包含多个独立指标，将所需 key 在同一会话交给 query_metrics。目录和未命中建议不能直接执行。
            AMBIGUOUS 每次只展示当前命中词的候选。重读时同时传选定的 metric_key 和原始 hint，优先展示问题中的维度。重读后仍为 AMBIGUOUS 时，继续请用户选择当前组，直到 RESOLVED。禁止自行选取或提前执行查询。
            REREAD_REQUIRED 表示当前组已确认。将 confirmedMetricKey 作为 metric_key，带原始 hint 重读，不再询问用户。
            restartRequired=true 时，在原会话和数据源仅用原始 hint 重新检索，省略 metric_key。
            """;

    @CliTool(
            description =
                    DESCRIPTION
                            + "用户选定后在同一会话调用 confirm_metric_choice，传当前组 choiceId 作为 choice_id 和所选"
                            + " metric_key，再重读。")
    @RequirePermission(value = PermissionEnum.SEMANTIC_METRIC_READ, userId = "#ctx.userId()")
    @Tool(
            name = "get_metric_caliber",
            converter = ToolResultBoConverter.class,
            description = DESCRIPTION + "有歧义时用 ask_user 展示候选，用户选定后重读。")
    public ToolResultBo getMetricCaliber(
            @ToolParam(
                            name = "datasource_id",
                            description = "数据源ID；仅当本会话恰有一个可用数据源时可以省略。",
                            required = false)
                    Integer datasourceId,
            @ToolParam(
                            name = "hint",
                            description = "指标名称、别名、完整 key 或用户原问题，最多 4096 个字符。",
                            required = false)
                    String hint,
            @ToolParam(
                            name = "metric_key",
                            description = "数据源内唯一指标 key，优先于 hint，仅精确匹配。",
                            required = false)
                    String metricKey,
            @ToolParam(name = "page", description = "仅浏览目录时使用，页码从 1 开始。", required = false)
                    Integer page,
            @ToolParam(
                            name = "cursor",
                            description = "目录续查时传上一页的 nextCursor，省略 page、hint 和 metric_key。",
                            required = false)
                    String cursor,
            ToolCallContext ctx) {
        if ((metricKey != null || hint != null) && (page != null || cursor != null))
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("page 和 cursor 仅用于浏览指标目录")
                    .toException();
        var user = permissions.user(ctx.userId());
        var datasource = datasourceResolver.resolve(ctx, datasourceId);
        if (metricKey == null && hint == null) {
            return queries.catalog(
                    datasource.getId(),
                    user,
                    Optional.ofNullable(page),
                    Optional.ofNullable(cursor));
        }
        return clarification.lookup(
                ctx, datasource, user, Optional.ofNullable(metricKey), Optional.ofNullable(hint));
    }
}
