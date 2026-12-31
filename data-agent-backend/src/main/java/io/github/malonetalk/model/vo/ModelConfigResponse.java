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
package io.github.malonetalk.model.vo;

import java.time.LocalDateTime;

/** 模型配置管理响应；只暴露是否已设置密钥，不返回明文 apiKey。 */
public record ModelConfigResponse(
        Integer id,
        String name,
        Integer endpointId,
        String endpointName,
        String provider,
        String baseUrl,
        String modelName,
        boolean hasApiKey,
        Boolean thinkingEnabled,
        String status,
        String description,
        LocalDateTime createTime,
        LocalDateTime updateTime)
        implements BaseVo {}
