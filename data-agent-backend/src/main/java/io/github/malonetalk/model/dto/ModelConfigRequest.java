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
import jakarta.validation.constraints.Size;

/** 创建或更新模型配置的请求；不接收 baseUrl，接入地址只来自管理员接入点。 */
public record ModelConfigRequest(
        @NotBlank(message = "name 不能为空") @Size(max = 128) String name,
        @NotNull(message = "endpointId 不能为空") Integer endpointId,
        @NotBlank(message = "modelName 不能为空") @Size(max = 128) String modelName,
        @Size(max = 500) String apiKey,
        Boolean clearApiKey,
        Boolean thinkingEnabled,
        @Size(max = 500) String description) {}
