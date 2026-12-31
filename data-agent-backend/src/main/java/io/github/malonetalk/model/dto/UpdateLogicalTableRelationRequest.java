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
import io.github.malonetalk.enums.LogicalTableRelationType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record UpdateLogicalTableRelationRequest(
        @NotNull(message = "datasourceId 不能为空") @JsonPropertyDescription("数据源 ID")
                Integer datasourceId,
        @NotNull(message = "relationId 不能为空") @JsonPropertyDescription("逻辑外键关系 ID")
                Integer relationId,
        @NotEmpty(message = "sourceColumnNames 不能为空") @JsonPropertyDescription("源列名列表；与目标列按位置一一配对")
                List<@NotBlank(message = "sourceColumnNames 不能包含空列名") String> sourceColumnNames,
        @NotBlank(message = "targetTableName 不能为空") @JsonPropertyDescription("目标表名；不能与源表相同")
                String targetTableName,
        @NotEmpty(message = "targetColumnNames 不能为空") @JsonPropertyDescription("目标列名列表；与源列按位置一一配对")
                List<@NotBlank(message = "targetColumnNames 不能包含空列名") String> targetColumnNames,
        @NotNull(message = "relationType 不能为空")
                @JsonPropertyDescription(
                        "关系方式：foreign_key 外键、one_to_one 一对一、one_to_many 一对多、many_to_one"
                                + " 多对一、many_to_many 多对多")
                LogicalTableRelationType relationType,
        @Size(max = 1000, message = "description 长度不能超过 1000")
                @JsonPropertyDescription("逻辑外键业务备注，最多1000字符")
                String description,
        @NotNull(message = "enabled 不能为空") @JsonPropertyDescription("是否启用关系；启用前会校验关系完整性")
                Boolean enabled) {}
