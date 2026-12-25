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
import io.github.malonetalk.common.ToolCallConstants;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.model.bo.MetricExecutionRequestBo;
import io.github.malonetalk.model.bo.MetricExecutionRequestBo.Comparison;
import io.github.malonetalk.model.bo.MetricExecutionRequestBo.Filter;
import io.github.malonetalk.model.bo.MetricExecutionRequestBo.Grain;
import io.github.malonetalk.model.bo.MetricExecutionRequestBo.Order;
import io.github.malonetalk.model.bo.MetricExecutionRequestBo.TimeRange;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.ToolResultBo;
import io.github.malonetalk.service.asset.MetricExecutionService;
import io.github.malonetalk.spi.DataAgentTool;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class QueryMetricsTool implements DataAgentTool {
    private final ToolDatasourceResolver datasources;
    private final MetricExecutionService execution;

    @CliTool
    @RequirePermission(value = PermissionEnum.SEMANTIC_METRIC_READ, userId = "#ctx.userId()")
    @Tool(
            name = ToolCallConstants.QUERY_METRICS,
            converter = ToolResultBoConverter.class,
            description =
                    """
                    按 get_metric_caliber 确认的指标口径查询真实数据。仅组合相同来源表的指标，不能传 SQL 或覆盖口径。
                    同表分组传检索结果 dimensionsByTable 对应表下的 field，其他维度和过滤字段用 get_table_schema 核实。跨表字段写 表名.字段名，仅接受唯一可用的关联路径。
                    返回已应用倍率的指标值、已配置的单位和币种、有限预览和 Result ID。百分比以比值返回，NULL 不等于零。
                    truncated=true 时必须缩小范围或调整分组后重新查询，不能汇总预览或导出截断结果。
                    """)
    public ToolResultBo queryMetrics(
            @ToolParam(name = "datasource_id", description = "仅会话只有一个可用数据源时可省略。", required = false)
                    Integer datasourceId,
            @ToolParam(
                            name = "metric_keys",
                            description =
                                    "1 至 32 个不重复的指标 key。每个 key 都须在同一会话、同一数据源经 get_metric_caliber 取得"
                                            + " RESOLVED，口径变化后须重新读取。")
                    List<String> keys,
            @ToolParam(name = "dimensions", description = "分组字段数组，最多 32 个，默认不分组。", required = false)
                    List<String> dimensions,
            @ToolParam(
                            name = "time_range",
                            description = "要求日期或日期时间列，start 含、end 不含，均为 YYYY-MM-DD。",
                            required = false)
                    TimeRange range,
            @ToolParam(
                            name = "time_grain",
                            description = "MySQL 和 OceanBase 支持时间分组，输出 time_bucket。周从周一开始。",
                            required = false)
                    Grain grain,
            @ToolParam(
                            name = "comparison",
                            required = false,
                            description =
                                    "YOY 同比要求完整自然月区间，MOM 月环比要求单个完整自然月。须指定 time_range，使用同一时间字段，不与"
                                            + " time_grain 同用。每项输出原 key、本期对应的 key_previous 和增长率"
                                            + " key_growth（比值，比较期为零或缺失时返回 NULL）。")
                    Comparison comparison,
            @ToolParam(
                            name = "filters",
                            description =
                                    "最多 64 个条件，按 AND 组合。每项最多 1000 个值，合计最多 4096 个值。每项含"
                                        + " field、operator、value。IN/NOT_IN 和 BETWEEN"
                                        + " 用数组，IS_NULL/IS_NOT_NULL 省略值。数值、布尔值和文本须匹配字段类型，日期和日期时间用"
                                        + " ISO 字符串。",
                            required = false)
                    List<Filter> filters,
            @ToolParam(
                            name = "order_by",
                            description = "最多 32 个排序项，每项含输出字段 field 和 direction (ASC/DESC)。",
                            required = false)
                    List<Order> order,
            @ToolParam(
                            name = "limit",
                            description = "排序后取前 N 条，须为正整数并指定 order_by。",
                            required = false)
                    Integer limit,
            ToolCallContext ctx) {
        var request =
                MetricExecutionRequestBo.builder()
                        .metricKeys(keys)
                        .dimensions(dimensions == null ? List.of() : dimensions)
                        .timeRange(Optional.ofNullable(range))
                        .timeGrain(Optional.ofNullable(grain))
                        .comparison(Optional.ofNullable(comparison))
                        .filters(filters == null ? List.of() : filters)
                        .orderBy(order == null ? List.of() : order)
                        .limit(Optional.ofNullable(limit))
                        .build();
        return execution.execute(datasources.resolve(ctx, datasourceId), request, ctx);
    }
}
