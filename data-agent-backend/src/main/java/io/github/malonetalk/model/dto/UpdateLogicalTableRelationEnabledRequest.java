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
import jakarta.validation.constraints.NotNull;

public record UpdateLogicalTableRelationEnabledRequest(
        @NotNull(message = "datasourceId 不能为空") @JsonPropertyDescription("数据源 ID")
                Integer datasourceId,
        @NotNull(message = "relationId 不能为空") @JsonPropertyDescription("逻辑外键关系 ID")
                Integer relationId,
        @NotNull(message = "enabled 不能为空") @JsonPropertyDescription("是否启用关系；启用前会校验关系完整性")
                Boolean enabled) {}
