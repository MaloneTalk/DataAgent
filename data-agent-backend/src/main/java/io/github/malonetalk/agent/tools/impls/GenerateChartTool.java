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
import io.github.malonetalk.model.bo.ChartOptionsBo;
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
                    支持 bar、line、pie、scatter、combo、stacked_bar、horizontal_bar、heatmap、waterfall，最多20个“分组×指标”系列。
                    bar/line/stacked_bar/horizontal_bar 支持多个指标和可选分组；stacked_bar 将整图所有系列堆入同一组，horizontal_bar 使用横向数值轴。
                    combo 必须在 options.lineFields 指定 y_fields 的非空真子集：这些字段为右轴折线，其余字段为左轴柱形。
                    pie 仅支持单个非负指标且不分组；scatter 要求横纵轴均为数值。
                    heatmap 必须提供 options.heatmapYField 作为第二类别列，y_fields 只能有一个数值列且不分组；两类别组合必须唯一，空数值保持空白，不补零。
                    waterfall 使用单个数值列且不分组，按输入顺序从0累计增减量，不自动添加总计；可用 options.totalField 指定bool或数值0/1列，true/1行表示当前累计总值，false/0行表示增减量。
                    类别维度以最终显示文本判断唯一性；需要排序或聚合时先处理结果，不能在图表里猜测数据含义。
                    options.referenceLines 最多10条：field属于y_fields，type为constant/average/min/max；仅constant需要有限数字value，label可选。
                    pie/heatmap不支持参考线；waterfall只支持constant并表示累计轴标线。options.dataZoom默认false，pie不能开启。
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
                            description =
                                    "图表类型：bar、line、pie、scatter、combo（双轴柱线）、stacked_bar（堆叠柱）、horizontal_bar（横向柱）、heatmap（热力）或"
                                        + " waterfall（瀑布）。")
                    String chartType,
            @ToolParam(name = "title", description = "简洁准确的图表标题，不能将样本预览描述为总体结论。") String title,
            @ToolParam(name = "x_field", description = "已有结果中用作分类轴或散点横轴的列名；scatter 要求该列为数值。")
                    String xField,
            @ToolParam(
                            name = "y_fields",
                            description = "已有结果中作为指标的数值列名列表；pie、heatmap、waterfall只允许一列。")
                    List<String> yFields,
            @ToolParam(
                            name = "series_field",
                            description = "可选的已有结果分组列名；pie、heatmap、waterfall不支持分组。",
                            required = false)
                    String seriesField,
            @ToolParam(
                            name = "options",
                            description =
                                    "可选展示配置，嵌套字段使用camelCase：lineFields、heatmapYField、totalField、referenceLines、dataZoom。仅填写当前图表支持的选项，禁止传入额外数据或代码。",
                            required = false)
                    ChartOptionsBo options,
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
                                    .options(options)
                                    .build();
                    var chart =
                            chartService.generate(resultId, spec, memory.getMessages(), context);
                    return new ToolResultBo(
                            "Result ID: " + chart.resultId() + "\nChart generated: " + title,
                            Map.of(ChartPayloadBo.METADATA_KEY, converter.toReference(chart)));
                });
    }
}
