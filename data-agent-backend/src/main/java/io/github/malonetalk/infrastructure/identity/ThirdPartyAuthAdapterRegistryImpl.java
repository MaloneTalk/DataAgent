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
package io.github.malonetalk.infrastructure.identity;

import io.github.malonetalk.enums.ThirdPartyAuthAdapterType;
import io.github.malonetalk.spi.identity.ThirdPartyAuthAdapter;
import io.github.malonetalk.spi.identity.ThirdPartyAuthAdapterRegistry;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** 汇总 Spring 注册的认证适配器；重复的 adapter 类型在启动期失败，避免运行期分派不确定。 */
@Component
public class ThirdPartyAuthAdapterRegistryImpl implements ThirdPartyAuthAdapterRegistry {

    private final Map<ThirdPartyAuthAdapterType, ThirdPartyAuthAdapter> adapters;

    public ThirdPartyAuthAdapterRegistryImpl(List<ThirdPartyAuthAdapter> adapters) {
        Map<ThirdPartyAuthAdapterType, ThirdPartyAuthAdapter> registry = new LinkedHashMap<>();
        for (ThirdPartyAuthAdapter adapter : adapters) {
            ThirdPartyAuthAdapterType type = adapter.type();
            if (type == null) {
                throw new IllegalStateException("Third-party auth adapter type must not be null.");
            }
            ThirdPartyAuthAdapter previous = registry.put(type, adapter);
            if (previous != null) {
                throw new IllegalStateException("Duplicate third-party auth adapter type: " + type);
            }
        }
        this.adapters = Collections.unmodifiableMap(registry);
    }

    @Override
    public List<ThirdPartyAuthAdapter> all() {
        return List.copyOf(adapters.values());
    }

    @Override
    public Optional<ThirdPartyAuthAdapter> find(ThirdPartyAuthAdapterType type) {
        return Optional.ofNullable(type == null ? null : adapters.get(type));
    }
}
