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
package io.github.malonetalk.service.permission.impl;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.malonetalk.enums.ThirdPartyAuthPurpose;
import io.github.malonetalk.properties.ThirdPartyAuthProperties;
import io.github.malonetalk.utils.RandomCodeUtils;
import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** 单实例有界内存保存第三方授权 state 和一次性登录交换码，消费即删除并按 TTL 自动过期。 */
@Component
public class ThirdPartyAuthStateStore {

    private static final int STATE_LENGTH = 32;
    private static final int EXCHANGE_CODE_LENGTH = 48;

    private final ThirdPartyAuthProperties properties;
    private final Cache<String, StateEntry> states;
    private final Cache<String, ExchangeEntry> exchangeCodes;

    public ThirdPartyAuthStateStore(ThirdPartyAuthProperties properties) {
        this.properties = properties;
        long stateMaxEntries = Math.max(1, properties.getStateMaxEntries());
        long exchangeMaxEntries = Math.max(1, properties.getExchangeCodeMaxEntries());
        this.states =
                Caffeine.newBuilder()
                        .maximumSize(stateMaxEntries)
                        .expireAfterWrite(safeTtl(properties.getStateTtl(), Duration.ofMinutes(10)))
                        .build();
        this.exchangeCodes =
                Caffeine.newBuilder()
                        .maximumSize(exchangeMaxEntries)
                        .expireAfterWrite(
                                safeTtl(properties.getExchangeCodeTtl(), Duration.ofMinutes(2)))
                        .build();
    }

    /** 生成高熵 state 值；调用方完成适配器授权地址生成后调用 {@link #saveState} 持久化。 */
    public String newStateValue() {
        return RandomCodeUtils.alphanumeric(STATE_LENGTH);
    }

    /** 保存一次性授权状态、浏览器 flowId 和适配器附加属性（如 nonce/PKCE）。 */
    public void saveState(
            String state,
            ThirdPartyAuthPurpose purpose,
            String provider,
            Integer userId,
            String flowId,
            Map<String, String> attributes) {
        long now = System.nanoTime();
        long ttlNanos = safeDuration(properties.getStateTtl(), Duration.ofMinutes(10)).toNanos();
        Map<String, String> immutableAttributes =
                attributes == null
                        ? Map.of()
                        : Collections.unmodifiableMap(new LinkedHashMap<>(attributes));
        states.put(
                state,
                new StateEntry(
                        purpose, provider, userId, flowId, immutableAttributes, now + ttlNanos));
    }

    public Optional<StateData> consumeState(String state) {
        if (state == null || state.isBlank()) {
            return Optional.empty();
        }
        long now = System.nanoTime();
        StateEntry entry = states.asMap().remove(state);
        if (entry == null || entry.expiresAtNanos() <= now) {
            return Optional.empty();
        }
        return Optional.of(
                new StateData(
                        entry.purpose(),
                        entry.provider(),
                        entry.userId(),
                        entry.flowId(),
                        entry.attributes()));
    }

    public String createExchangeCode(Integer userId, String provider, String flowId) {
        long now = System.nanoTime();
        long ttlNanos =
                safeDuration(properties.getExchangeCodeTtl(), Duration.ofMinutes(2)).toNanos();
        String code = RandomCodeUtils.alphanumeric(EXCHANGE_CODE_LENGTH);
        exchangeCodes.put(code, new ExchangeEntry(userId, provider, flowId, now + ttlNanos));
        return code;
    }

    public Optional<ExchangeData> consumeExchangeCode(String code) {
        if (code == null || code.isBlank()) {
            return Optional.empty();
        }
        long now = System.nanoTime();
        ExchangeEntry entry = exchangeCodes.asMap().remove(code);
        if (entry == null || entry.expiresAtNanos() <= now) {
            return Optional.empty();
        }
        return Optional.of(new ExchangeData(entry.userId(), entry.provider(), entry.flowId()));
    }

    private Duration safeTtl(Duration duration, Duration fallback) {
        return safeDuration(duration, fallback);
    }

    private Duration safeDuration(Duration duration, Duration fallback) {
        if (duration == null || duration.isZero() || duration.isNegative()) {
            return fallback;
        }
        try {
            // 防止配置为超大值时 toNanos 溢出影响 expiresAt 计算。
            duration.toNanos();
            return duration;
        } catch (ArithmeticException exception) {
            return fallback;
        }
    }

    public record StateData(
            ThirdPartyAuthPurpose purpose,
            String provider,
            Integer userId,
            String flowId,
            Map<String, String> attributes) {}

    public record ExchangeData(Integer userId, String provider, String flowId) {}

    private record StateEntry(
            ThirdPartyAuthPurpose purpose,
            String provider,
            Integer userId,
            String flowId,
            Map<String, String> attributes,
            long expiresAtNanos) {}

    private record ExchangeEntry(
            Integer userId, String provider, String flowId, long expiresAtNanos) {}
}
