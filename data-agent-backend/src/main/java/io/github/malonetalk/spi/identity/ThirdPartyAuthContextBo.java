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
package io.github.malonetalk.spi.identity;

import io.github.malonetalk.enums.ThirdPartyAuthAdapterType;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.Builder;

/** 认证适配器执行所需的平台上下文；settings 位于服务端内存，可能包含已解密密钥，禁止日志输出。 */
@Builder
public record ThirdPartyAuthContextBo(
        String provider,
        ThirdPartyAuthAdapterType adapter,
        String redirectUri,
        Map<String, String> settings) {

    public ThirdPartyAuthContextBo {
        settings =
                settings == null
                        ? Map.of()
                        : Collections.unmodifiableMap(new LinkedHashMap<>(settings));
    }
}
