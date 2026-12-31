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
package io.github.malonetalk.model.dto;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import io.github.malonetalk.enums.ColumnSemanticType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ColumnSemanticUpdateRequest(
        @NotNull(message = "datasourceId 不能为空") @JsonPropertyDescription("数据源 ID")
                Integer datasourceId,
        @NotBlank(message = "columnName 不能为空") @JsonPropertyDescription("列名") String columnName,
        @JsonPropertyDescription("列的业务语义描述") String columnDescription,
        @JsonPropertyDescription("语义类型：IDENTIFIER 标识、DIMENSION 维度、MEASURE 度量、TIME 时间、LOCATION 地点")
                ColumnSemanticType semanticType,
        @NotNull(message = "isVisible 不能为空") @JsonPropertyDescription("是否对 AI 可见")
                Boolean isVisible) {}
