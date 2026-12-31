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
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record JdbcDriverDto(
        @NotBlank(message = "coordinates 不能为空")
                @JsonPropertyDescription("Maven 坐标 groupId:artifactId:version")
                String coordinates,
        @Size(max = 255, message = "name 长度不能超过 255")
                @JsonPropertyDescription("驱动名称；留空时使用 artifactId")
                String name,
        @JsonPropertyDescription("可选的驱动类名；同一坐标包含多个 java.sql.Driver 时用于选择或追加驱动类")
                String driverClassName,
        @JsonPropertyDescription("驱动描述") String description) {}
