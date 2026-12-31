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

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.Map;

/** 指定数据源下的完整表、列和行授权。 */
public record RoleDataScopeDto(
        @NotNull Integer datasourceId,
        @NotNull List<@NotBlank String> tableNames,
        @NotNull Map<@NotBlank String, @NotNull List<@NotBlank String>> hiddenColumns,
        @NotNull Map<@NotBlank String, @NotNull RowPolicy> rowPolicies,
        @NotBlank String scopeVersion) {
    public record RowPolicy(String mode, List<Condition> conditions) {}

    public record Condition(String column, String operator, String source, List<String> values) {}
}
