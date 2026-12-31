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
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record PhysicalTableCandidatePageQuery(
        @NotNull(message = "datasourceId 不能为空") @JsonPropertyDescription("数据源 ID")
                Integer datasourceId,
        @Min(value = 1, message = "page 不能小于 1") @JsonPropertyDescription("页码，从 1 开始") Integer page,
        @Min(value = 1, message = "pageSize 不能小于 1") @JsonPropertyDescription("每页条数")
                Integer pageSize,
        @JsonPropertyDescription("搜索关键字") String keyword,
        @Pattern(regexp = "^(?i)(asc|desc)$", message = "sortOrder must be asc or desc.")
                @JsonPropertyDescription("排序方向：asc 或 desc")
                String sortOrder) {}
