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
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;

/** 用户列表分页条件；可按账号启停状态筛选，未指定时返回全部状态。 */
public record UserPageQuery(
        @Min(1) @JsonPropertyDescription("页码，从 1 开始") Integer page,
        @Min(1) @JsonPropertyDescription("每页条数") Integer pageSize,
        @Pattern(regexp = "^(?i)(asc|desc)$", message = "sortOrder must be asc or desc.")
                @JsonPropertyDescription("排序方向：asc 或 desc")
                String sortOrder,
        @Min(0) @Max(1) @JsonPropertyDescription("状态筛选：1 启用，0 禁用") Integer status) {}
