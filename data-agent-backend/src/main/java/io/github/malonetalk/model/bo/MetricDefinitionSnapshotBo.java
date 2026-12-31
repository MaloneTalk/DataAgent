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

import com.fasterxml.jackson.annotation.JsonFormat;
import io.github.malonetalk.enums.MetricCalculationType;
import io.github.malonetalk.enums.MetricDefinitionType;
import io.github.malonetalk.enums.MetricValueType;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 口径版本的固定序列化结构。字段顺序、小数格式及两个空时间字段参与既有版本计算。 */
public record MetricDefinitionSnapshotBo(
        Integer id,
        Integer datasourceId,
        String metricKey,
        String name,
        String aliases,
        MetricDefinitionType definitionType,
        Integer sourceTableId,
        String measureExpr,
        String filters,
        String timeField,
        MetricCalculationType calculationType,
        MetricValueType valueType,
        String unit,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal resultMultiplier,
        String currencyCode,
        String description,
        LocalDateTime createTime,
        LocalDateTime updateTime) {}
