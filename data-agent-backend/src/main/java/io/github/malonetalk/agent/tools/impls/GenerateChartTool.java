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

import io.agentscope.core.memory.Memory;
import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;
import io.github.malonetalk.agent.tools.DataAgentTool;
import io.github.malonetalk.agent.tools.ToolExceptionMapper;
import io.github.malonetalk.agent.tools.ToolResultBoConverter;
import io.github.malonetalk.model.bo.ChartPayloadBo;
import io.github.malonetalk.model.bo.ChartSpecBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.ToolResultBo;
import io.github.malonetalk.model.converter.ChartConverter;
import io.github.malonetalk.service.asset.ChartService;
import io.github.malonetalk.service.metric.MetricClarificationService;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class GenerateChartTool implements DataAgentTool {

    private final MetricClarificationService clarification;
    private final ChartService chartService;
    private final ChartConverter converter;
    private final ToolExceptionMapper toolExceptionMapper;

    @Tool(
            name = "generate_chart",
            converter = ToolResultBoConverter.class,
            description =
                    """
                    将本会话 preview_data 或 execute_python 的已有真实结果映射为交互图表，图表直接展示在聊天中。
                    必须提供未截断、非空的 Result ID；只填写图表类型和字段映射，不传入数据或代码。
                    此工具直接读取已有快照，不查库、不补齐未保存的数据，也不重新计算指标；需要统计或排序时先用 SQL 或 execute_python 完成。
                    preview_data 文本最多展示前100行，图表使用其 Result ID 对应的完整快照；不能把展示行数当作快照行数或总体规模。
                    图表最多2000行；超限或存在重复维度时，应先按正确口径聚合或调整结果结构。
                    支持 bar、line、pie、scatter。折线图和柱状图支持多个指标及可选分组。
                    饼图仅支持一个非负指标且不分组；散点图要求横纵轴均为数值。
                    修改展示方式可复用同一来源 Result ID；图表数据按需加载，完整数据不写入会话历史。
                    成功返回图表 Result ID，可在报告中用 {{chart:Result ID}} 引用。
                    """)
    public ToolResultBo generateChart(
            @ToolParam(
                            name = "result_id",
                            description = "本会话 preview_data 或 execute_python 返回的未截断、非空 Result ID。")
                    String resultId,
            @ToolParam(
                            name = "chart_type",
                            description = "图表类型：bar（柱状）、line（折线）、pie（饼图）或 scatter（散点）。")
                    String chartType,
            @ToolParam(name = "title", description = "简洁准确的图表标题，不能将样本预览描述为总体结论。") String title,
            @ToolParam(name = "x_field", description = "已有结果中用作分类轴或散点横轴的列名；scatter 要求该列为数值。")
                    String xField,
            @ToolParam(name = "y_fields", description = "已有结果中作为指标的数值列名列表；pie 只允许一列。")
                    List<String> yFields,
            @ToolParam(
                            name = "series_field",
                            description = "可选的已有结果分组列名；pie 不支持分组。",
                            required = false)
                    String seriesField,
            Memory memory,
            ToolCallContext context) {
        return toolExceptionMapper.runResult(
                () -> {
                    clarification.requireResolved(context);
                    var spec =
                            ChartSpecBo.builder()
                                    .chartType(chartType)
                                    .title(title)
                                    .xField(xField)
                                    .yFields(yFields)
                                    .seriesField(Optional.ofNullable(seriesField).orElse(""))
                                    .build();
                    var chart =
                            chartService.generate(resultId, spec, memory.getMessages(), context);
                    return new ToolResultBo(
                            "Result ID: " + chart.resultId() + "\nChart generated: " + title,
                            Map.of(ChartPayloadBo.METADATA_KEY, converter.toReference(chart)));
                });
    }
}
