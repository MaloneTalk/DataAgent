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
import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;

/** 单实例内存登录失败限流：按规范化用户名与 IP 计数，达到阈值后临时锁定。 */
@Component
public class LoginAttemptLimiter {

    private static final int MAX_FAILURES = 5;
    private static final long WINDOW_NANOS = TimeUnit.MINUTES.toNanos(10);
    private static final long LOCK_NANOS = TimeUnit.MINUTES.toNanos(10);
    private static final long MAX_TRACKED_KEYS = 10_000;
    private static final Duration IDLE_TTL = Duration.ofMinutes(30);

    private final Cache<String, AttemptState> attempts =
            Caffeine.newBuilder().maximumSize(MAX_TRACKED_KEYS).expireAfterAccess(IDLE_TTL).build();

    /** 生成限流键：用户名去空白并转小写，避免大小写差异绕过计数。 */
    public String key(String username, String clientIp) {
        String normalizedUsername =
                username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
        String normalizedIp = clientIp == null || clientIp.isBlank() ? "-" : clientIp.trim();
        return normalizedUsername + "|" + normalizedIp;
    }

    /** 返回当前锁定剩余秒数；未锁定返回 0。 */
    public long retryAfterSeconds(String key) {
        return remainingLockSeconds(attempts.getIfPresent(key), System.nanoTime());
    }

    /** 原子累计失败次数并返回本次失败后的剩余次数或锁定时间。 */
    public FailureOutcome recordFailure(String key) {
        long now = System.nanoTime();
        AttemptState updated =
                attempts.asMap()
                        .compute(
                                key,
                                (ignored, existing) -> {
                                    AttemptState state = existing;
                                    if (state == null || windowExpired(state, now)) {
                                        state = new AttemptState(0, now, 0);
                                    }
                                    int failures = state.failures() + 1;
                                    long lockedUntil = state.lockedUntilNanos();
                                    if (failures >= MAX_FAILURES && lockedUntil <= now) {
                                        lockedUntil = now + LOCK_NANOS;
                                    }
                                    return new AttemptState(
                                            failures, state.windowStartNanos(), lockedUntil);
                                });
        int remainingAttempts = Math.max(0, MAX_FAILURES - updated.failures());
        return new FailureOutcome(remainingAttempts, remainingLockSeconds(updated, now));
    }

    private long remainingLockSeconds(AttemptState state, long now) {
        if (state == null || state.lockedUntilNanos() <= 0) {
            return 0;
        }
        long remaining = state.lockedUntilNanos() - now;
        if (remaining <= 0) {
            return 0;
        }
        return (remaining + TimeUnit.SECONDS.toNanos(1) - 1) / TimeUnit.SECONDS.toNanos(1);
    }

    /** 登录成功后清除该键的失败计数与锁定状态。 */
    public void reset(String key) {
        attempts.invalidate(key);
    }

    private boolean windowExpired(AttemptState state, long now) {
        return now - state.windowStartNanos() >= WINDOW_NANOS && state.lockedUntilNanos() <= now;
    }

    /** 本次失败后的限流结果；locked 时 retryAfterSeconds 为正数。 */
    public record FailureOutcome(int remainingAttempts, long retryAfterSeconds) {}

    private record AttemptState(int failures, long windowStartNanos, long lockedUntilNanos) {}
}
