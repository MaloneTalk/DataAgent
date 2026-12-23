/*
 * Copyright (C) 2026 github.com/MaloneTalk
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
package io.github.malonetalk.service.permission.impl;

import io.github.malonetalk.enums.ThirdPartyAuthPurpose;
import io.github.malonetalk.properties.ThirdPartyAuthProperties;
import io.github.malonetalk.utils.RandomCodeUtils;
import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 单实例内存保存第三方授权 state 和一次性登录交换码，消费即删除并按 TTL 清理。 */
@Component
@RequiredArgsConstructor
public class ThirdPartyAuthStateStore {

    private static final int STATE_LENGTH = 32;
    private static final int EXCHANGE_CODE_LENGTH = 48;
    private static final long CLEANUP_INTERVAL = 128;

    private final ThirdPartyAuthProperties properties;
    private final ConcurrentHashMap<String, StateEntry> states = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, ExchangeEntry> exchangeCodes =
            new ConcurrentHashMap<>();
    private final AtomicLong writes = new AtomicLong();

    /** 生成高熵 state 值；调用方完成适配器授权地址生成后调用 {@link #saveState} 持久化。 */
    public String newStateValue() {
        return RandomCodeUtils.alphanumeric(STATE_LENGTH);
    }

    /** 保存一次性授权状态及适配器附加属性（如 nonce/PKCE）；attributes 仅保存在单实例内存中。 */
    public void saveState(
            String state,
            ThirdPartyAuthPurpose purpose,
            String provider,
            Integer userId,
            Map<String, String> attributes) {
        long now = System.nanoTime();
        long ttlNanos = ttlNanos(properties.getStateTtl(), TimeUnit.MINUTES.toNanos(10));
        cleanupIfNeeded(now);
        Map<String, String> immutableAttributes =
                attributes == null
                        ? Map.of()
                        : Collections.unmodifiableMap(new LinkedHashMap<>(attributes));
        states.put(
                state,
                new StateEntry(purpose, provider, userId, immutableAttributes, now + ttlNanos));
    }

    public Optional<StateData> consumeState(String state) {
        if (state == null || state.isBlank()) {
            return Optional.empty();
        }
        long now = System.nanoTime();
        StateEntry entry = states.remove(state);
        if (entry == null || entry.expiresAtNanos() <= now) {
            return Optional.empty();
        }
        return Optional.of(
                new StateData(
                        entry.purpose(), entry.provider(), entry.userId(), entry.attributes()));
    }

    public String createExchangeCode(Integer userId, String provider) {
        long now = System.nanoTime();
        long ttlNanos = ttlNanos(properties.getExchangeCodeTtl(), TimeUnit.MINUTES.toNanos(2));
        cleanupIfNeeded(now);
        String code = RandomCodeUtils.alphanumeric(EXCHANGE_CODE_LENGTH);
        exchangeCodes.put(code, new ExchangeEntry(userId, provider, now + ttlNanos));
        return code;
    }

    public Optional<ExchangeData> consumeExchangeCode(String code) {
        if (code == null || code.isBlank()) {
            return Optional.empty();
        }
        long now = System.nanoTime();
        ExchangeEntry entry = exchangeCodes.remove(code);
        if (entry == null || entry.expiresAtNanos() <= now) {
            return Optional.empty();
        }
        return Optional.of(new ExchangeData(entry.userId(), entry.provider()));
    }

    private void cleanupIfNeeded(long now) {
        if (writes.incrementAndGet() % CLEANUP_INTERVAL != 0) {
            return;
        }
        states.entrySet().removeIf(entry -> entry.getValue().expiresAtNanos() <= now);
        exchangeCodes.entrySet().removeIf(entry -> entry.getValue().expiresAtNanos() <= now);
    }

    private long ttlNanos(Duration duration, long fallbackNanos) {
        if (duration == null || duration.isZero() || duration.isNegative()) {
            return fallbackNanos;
        }
        long nanos;
        try {
            nanos = duration.toNanos();
        } catch (ArithmeticException exception) {
            return fallbackNanos;
        }
        return nanos > 0 ? nanos : fallbackNanos;
    }

    public record StateData(
            ThirdPartyAuthPurpose purpose,
            String provider,
            Integer userId,
            Map<String, String> attributes) {}

    public record ExchangeData(Integer userId, String provider) {}

    private record StateEntry(
            ThirdPartyAuthPurpose purpose,
            String provider,
            Integer userId,
            Map<String, String> attributes,
            long expiresAtNanos) {}

    private record ExchangeEntry(Integer userId, String provider, long expiresAtNanos) {}
}
