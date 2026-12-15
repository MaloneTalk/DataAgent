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
import io.github.malonetalk.agent.tools.DataAgentTool;
import io.github.malonetalk.agent.tools.RestTool;
import io.github.malonetalk.agent.tools.ToolDatasourceResolver;
import io.github.malonetalk.agent.tools.ToolResultBoConverter;
import io.github.malonetalk.annotation.RequirePermission;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.ToolResultBo;
import io.github.malonetalk.service.metric.MetricClarificationService;
import io.github.malonetalk.service.permission.PermissionService;
import java.util.Optional;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@AllArgsConstructor
public class GetMetricCaliberTool implements DataAgentTool {

    private final PermissionService permissions;

    private final MetricClarificationService clarification;
    private final ToolDatasourceResolver datasourceResolver;

    @RestTool(
            description =
                    """
                    读取指标的准确业务口径：度量表达式、过滤条件、时间字段、计算方式、结果类型、单位、结果倍率、币种和说明。
                    生成 SQL 前先确认指标口径；已知稳定标识时优先使用 metric_key，否则可按名称、别名或用户原问题传 hint。
                    返回来源表和依赖指标的完整定义；这些只是定义，尚未执行查询或计算，不能作为真实结果回答用户。
                    按定义展开依赖，通过 preview_data 执行所需 SQL 并保存查询快照；可在 SQL 中聚合，不能汇总展示内容冒充总体。
                    preview_data 文本最多展示前100行，不代表快照只有100行。
                    结果倍率仅应用一次；百分比以比值计算，仅展示时乘100，不重复换算。
                    AMBIGUOUS 且 requiresClarification=true 时，必须展示候选并等待用户确认；确认后沿用同一会话，再按确认的 metric_key 读取至 RESOLVED。
                    多个独立指标应分别查询，不要求用户二选一；不得自动选择第一候选。未解决指标歧义前不能执行数据查询。
                    """)
    @RequirePermission(value = PermissionEnum.SEMANTIC_METRIC_READ, userId = "#ctx.userId()")
    @Tool(
            name = "get_metric_caliber",
            converter = ToolResultBoConverter.class,
            description =
                    """
                    读取指标的准确业务口径：度量表达式、过滤条件、时间字段、计算方式、结果类型、单位、结果倍率、币种和说明。
                    生成 SQL 前先确认指标口径；已知稳定标识时优先使用 metric_key，否则可按名称、别名或用户原问题传 hint。
                    返回来源表和依赖指标的完整定义；这些只是定义，尚未执行查询或计算，不能作为真实结果回答用户。
                    按定义展开依赖，通过 preview_data 执行所需 SQL 并保存查询快照；可在 SQL 中聚合，或用 execute_python 分析完整未截断快照。
                    preview_data 文本最多展示前100行，不代表快照只有100行；不能汇总展示内容冒充总体。
                    结果倍率仅应用一次；百分比以比值计算，仅展示时乘100，不重复换算。
                    AMBIGUOUS 且 requiresClarification=true 时，必须展示候选并通过 ask_user 等待用户确认，再按确认的 metric_key 读取至 RESOLVED。
                    多个独立指标应分别查询，不要求用户二选一；不得自动选择第一候选。未解决指标歧义前不能查询、分析、绘图、报告或导出。
                    """)
    public ToolResultBo getMetricCaliber(
            @ToolParam(
                            name = "datasource_id",
                            description = "数据源ID；仅当本会话恰有一个可用数据源时可以省略。",
                            required = false)
                    Integer datasourceId,
            @ToolParam(
                            name = "hint",
                            description = "可选的指标名称、别名或用户原问题，例如“上个月的GMV是多少”；与 metric_key 至少提供一项。",
                            required = false)
                    String hint,
            @ToolParam(
                            name = "metric_key",
                            description = "可选的数据源内稳定指标key；提供时优先于 hint，按精确口径读取。",
                            required = false)
                    String metricKey,
            ToolCallContext ctx) {
        var user = permissions.user(ctx.userId());
        var datasource = datasourceResolver.resolve(ctx, datasourceId);
        return clarification.lookup(
                ctx, datasource, user, Optional.ofNullable(metricKey), Optional.ofNullable(hint));
    }
}
