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

import io.github.malonetalk.model.po.ColumnInfo;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import lombok.Builder;
import lombok.With;

@Builder
public record MetricResolutionBo(
        List<MetricInfoBo> metrics,
        Optional<String> tableName,
        Set<String> referencedColumns,
        Optional<String> timeField,
        @With List<ColumnInfo> dimensions,
        @With Optional<MetricLookupBo.Match> match) {
    /** 解析器按根指标优先的顺序收集依赖。 */
    public MetricInfoBo root() {
        return metrics.get(0);
    }

    /** 批量解析与编译共享本次请求已获授权的来源列，不写入会话。 */
    public record Batch(List<MetricResolutionBo> resolutions, List<ColumnInfo> columns) {}
}
