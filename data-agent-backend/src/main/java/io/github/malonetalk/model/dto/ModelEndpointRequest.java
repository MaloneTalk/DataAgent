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
import jakarta.validation.constraints.Size;

/** 管理员维护接入点的请求；baseUrl 留空表示使用对应 Provider 的默认地址。 */
public record ModelEndpointRequest(
        @NotBlank(message = "name 不能为空") @Size(max = 128) String name,
        @NotBlank(message = "provider 不能为空") @Size(max = 64) String provider,
        @Size(max = 500) String baseUrl,
        @Size(max = 500) String description) {}
