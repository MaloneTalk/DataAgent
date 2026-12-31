/*
 * Copyright (C) 2026-2027 github.com/MaloneTalk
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
import io.github.malonetalk.spi.DataAgentTool;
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
            先确定用户最终要查的指标，区分分组、筛选和排除项。已知 key 用 metric_key，否则用 hint 传目标名称或别名。工具按词匹配，不判断否定或纠正。只在原句中提到的指标都要查时才传原句。例如“不看退款额，只看净销售额”传“净销售额”，“不含税销售额”保留完整名称。省略两项浏览目录。
            RESOLVED 后按原问题逐项核对 items，剔除明确排除的指标，补查遗漏项。核对名称（包括括号内的限定）、命中词 matchedTerm、命中来源 matchedBy、说明、结果类型 valueType、单位 unit 和币种 currencyCode（如有）。若 matchedTerm 漏掉“净”等限定，不能用销售额代替净销售额。按完整目标名或别名补查，仍不确定先问用户。
            部分命中时先核对 suggestions 中更完整的名称。RESOLVED 和 NOT_FOUND 中的建议都须经用户确认后按 metric_key 重新检索。仅将核对过的 RESOLVED.items 中的 key 在同一会话交给 query_metrics。按 sourceTable 从 dimensionsByTable 获取可见分组维度。
            AMBIGUOUS 时只展示当前组候选。若只命中部分名称，提醒用户核对原问题的口径限定。由用户选择，禁止自行选取或提前执行。重读时传选定的 metric_key 和原始 hint。从调用历史取回触发本轮澄清时实际传入的 hint，勿用用户原句替代改写过的 hint。若仍为 AMBIGUOUS，逐组确认直到 RESOLVED。
            REREAD_REQUIRED 表示当前组已确认。将 confirmedMetricKey 作为 metric_key，带原始 hint 重读，无需重复确认。
            任一组候选都不合适、遇到 CANCEL_REQUIRED 或找不回原始 hint 时，请用户决定是否取消本轮。不得自行取消。
            restartRequired=true 时，在原会话和数据源仅用原始 hint 重新检索，省略 metric_key。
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
            @ToolParam(
                            name = "hint",
                            description = "最终目标名称、别名或完整 key。保留口径限定，去掉排除项和被纠正的目标，最多 4096 个字符。",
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
        var id = datasourceResolver.resolveId(ctx, datasourceId);
        if (metricKey == null && hint == null) {
            return queries.catalog(id, ctx, Optional.ofNullable(page), Optional.ofNullable(cursor));
        }
        return clarification.lookup(
                ctx, id, Optional.ofNullable(metricKey), Optional.ofNullable(hint));
    }
}
