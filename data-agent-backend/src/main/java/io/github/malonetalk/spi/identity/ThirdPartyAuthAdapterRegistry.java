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
import java.util.List;
import java.util.Optional;

/** 认证协议适配器注册表；按平台配置的 adapter 类型分派具体协议实现。 */
public interface ThirdPartyAuthAdapterRegistry {

    /** 返回已注册的全部适配器。 */
    List<ThirdPartyAuthAdapter> all();

    /** 按适配器类型查找实现；未知类型返回空。 */
    Optional<ThirdPartyAuthAdapter> find(ThirdPartyAuthAdapterType type);
}
