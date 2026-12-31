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
import lombok.Builder;

/** 参考线只作用于已有指标字段；动态值由展示层基于已授权快照计算。 */
@Builder
public record ChartReferenceLineBo(
        /** 参考线对应的指标，必须属于图表 yFields。 */
        @ToolParam(name = "field", description = "参考线对应的已有数值列，必须是 y_fields 的成员。") String field,
        /** constant 为固定值，average/min/max 为该指标的均值、最小值或最大值。 */
        @ToolParam(name = "type", description = "constant、average、min 或 max；waterfall只能用constant。")
                String type,
        /** 只有 constant 必须填写有限数值，其他类型禁止填写。 */
        @ToolParam(
                        name = "value",
                        description = "constant必填有限数字；average/min/max不得填写。",
                        required = false)
                Double value,
        /** 可选展示名称，不改变参考线的指标或计算含义。 */
        @ToolParam(name = "label", description = "可选的参考线展示名称。", required = false) String label) {}
