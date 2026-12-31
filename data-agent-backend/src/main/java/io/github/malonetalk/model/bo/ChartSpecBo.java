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

import java.util.List;
import java.util.Optional;
import lombok.Builder;

/** 模型仅提供图表类型和字段映射；数据值来自已授权查询快照。 */
@Builder
public record ChartSpecBo(
        String chartType,
        String title,
        String xField,
        List<String> yFields,
        String seriesField,
        /** 可选的图表专属展示配置；旧快照缺失时使用默认值。 */
        ChartOptionsBo options) {

    /** 兼容未保存 options 的旧图表，不改变原有图表默认显示方式。 */
    public ChartSpecBo {
        options = Optional.ofNullable(options).orElseGet(() -> ChartOptionsBo.builder().build());
    }
}
