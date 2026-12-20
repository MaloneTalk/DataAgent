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

    @CliTool(
            description =
                    """
                    读取指标的准确业务口径：度量表达式、过滤条件、时间字段、计算方式、结果类型、单位、结果倍率、币种和说明。
                    省略 metric_key 和 hint 可分页浏览指标目录。查口径时优先使用 metric_key，也可按名称、别名或原问题传 hint。
                    返回来源表和依赖指标的完整定义；这些只是定义，尚未执行查询或计算，不能作为真实结果回答用户。
                    口径确认后用 query_metrics 查询真实结果，不能汇总展示内容冒充总体。
                    query_metrics 文本最多展示前100行，不代表快照只有100行。
                    结果倍率仅应用一次；百分比以比值计算，仅展示时乘100，不重复换算。
                    AMBIGUOUS 且 requiresClarification=true 时，必须展示候选并等待用户明确选择。沿用同一会话调用 confirm_metric_choice 确认，再按选定的 metric_key 读取至 RESOLVED。
                    多个独立指标应分别确认口径，不要求用户二选一；不得自动选择第一候选。未解决指标歧义前不能执行数据查询。
                    """)
    @RequirePermission(value = PermissionEnum.SEMANTIC_METRIC_READ, userId = "#ctx.userId()")
    @Tool(
            name = "get_metric_caliber",
            converter = ToolResultBoConverter.class,
            description =
                    """
                    读取指标的准确业务口径：度量表达式、过滤条件、时间字段、计算方式、结果类型、单位、结果倍率、币种和说明。
                    省略 metric_key 和 hint 可分页浏览指标目录。查口径时优先使用 metric_key，也可按名称、别名或原问题传 hint。
                    返回来源表和依赖指标的完整定义；这些只是定义，尚未执行查询或计算，不能作为真实结果回答用户。
                    按目标区间重算比率，不能平均每日比率或把 NULL 当作零。
                    结果倍率仅应用一次；百分比以比值计算，仅展示时乘100，不重复换算。
                    用 query_metrics 执行已定义指标，不能自行改写口径或汇总预览行冒充总体。
                    AMBIGUOUS 且 requiresClarification=true 时，必须用 ask_user 列出候选编号、key 和口径差异，等待用户选择，再按选定的 metric_key 读取至 RESOLVED。
                    多个独立指标应分别确认口径，不要求用户二选一；不得自动选择第一候选。未解决指标歧义前不能查询、分析、绘图、报告或导出。
                    """)
    public ToolResultBo getMetricCaliber(
            @ToolParam(
                            name = "datasource_id",
                            description = "数据源ID；仅当本会话恰有一个可用数据源时可以省略。",
                            required = false)
                    Integer datasourceId,
            @ToolParam(name = "hint", description = "指标名称、别名或用户原问题，最多 4096 个字符。", required = false)
                    String hint,
            @ToolParam(
                            name = "metric_key",
                            description = "可选的数据源内稳定指标key；提供时优先于 hint，按精确口径读取。",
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
