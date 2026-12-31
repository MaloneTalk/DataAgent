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

import com.fasterxml.jackson.annotation.JsonInclude;
import io.github.malonetalk.enums.MetricCalculationType;
import io.github.malonetalk.enums.MetricValueType;
import lombok.Builder;

/** 工具可展示的指标摘要。计算类型只在口径已确认时提供。 */
@Builder
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record MetricCandidateBo(
        String metricKey,
        String name,
        String description,
        String sourceTable,
        String timeField,
        MetricCalculationType calculationType,
        String matchedTerm,
        MetricLookupBo.MatchField matchedBy,
        MetricValueType valueType,
        String unit,
        String currencyCode) {}
