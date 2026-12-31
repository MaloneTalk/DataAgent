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
package io.github.malonetalk.model.bo;

import io.agentscope.core.tool.ToolParam;
import java.util.List;
import java.util.Optional;
import lombok.Builder;

/** 图表的可选展示规格；只描述快照字段的用途，不接受额外数据或执行代码。 */
@Builder
public record ChartOptionsBo(
        /** 组合图右轴折线字段，必须是 yFields 的非空真子集；其余字段显示为左轴柱形。 */
        @ToolParam(
                        name = "lineFields",
                        description = "仅 combo：y_fields 的非空真子集，指定右轴折线；其余字段为左轴柱形。",
                        required = false)
                List<String> lineFields,
        /** 热力图的第二类别维度，与 xField 共同确定唯一格子。 */
        @ToolParam(
                        name = "heatmapYField",
                        description = "仅 heatmap 必填：已有结果中的第二类别列，与 x_field 构成唯一格子。",
                        required = false)
                String heatmapYField,
        /** 瀑布图累计总值标志列，须独立于类别和指标列：true/1 为累计总值，false/0 为增减量。 */
        @ToolParam(
                        name = "totalField",
                        description =
                                "仅 waterfall：独立于x_field/y_fields的可选bool或数值0/1列；true/1表示当前累计总值，false/0表示增减量。不传时全部按增减量累计。",
                        required = false)
                String totalField,
        /** 最多十条指标参考线；瀑布图仅接受累计轴上的 constant 参考线。 */
        @ToolParam(
                        name = "referenceLines",
                        description = "最多10条参考线；pie/heatmap不支持，waterfall仅支持constant。",
                        required = false)
                List<ChartReferenceLineBo> referenceLines,
        /** 是否启用数据缩放，缺失时为 false；饼图不能开启。 */
        @ToolParam(
                        name = "dataZoom",
                        description = "是否启用图表数据缩放，默认false；pie禁止true。",
                        required = false)
                Boolean dataZoom) {

    /** 缺失配置保持默认，旧快照无需补写新字段。 */
    public ChartOptionsBo {
        lineFields = Optional.ofNullable(lineFields).orElse(List.of());
        referenceLines = Optional.ofNullable(referenceLines).orElse(List.of());
        dataZoom = Boolean.TRUE.equals(dataZoom);
    }
}
