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

import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Component;

/** 单实例内存登录失败限流：按规范化用户名与 IP 计数，达到阈值后临时锁定。 */
@Component
public class LoginAttemptLimiter {

    private static final int MAX_FAILURES = 5;
    private static final long WINDOW_NANOS = TimeUnit.MINUTES.toNanos(10);
    private static final long LOCK_NANOS = TimeUnit.MINUTES.toNanos(10);
    private static final long CLEANUP_INTERVAL = 256;

    private final ConcurrentHashMap<String, AttemptState> attempts = new ConcurrentHashMap<>();
    private final AtomicLong writes = new AtomicLong();

    /** 生成限流键：用户名去空白并转小写，避免大小写差异绕过计数。 */
    public String key(String username, String clientIp) {
        String normalizedUsername =
                username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
        String normalizedIp = clientIp == null || clientIp.isBlank() ? "-" : clientIp.trim();
        return normalizedUsername + "|" + normalizedIp;
    }

    /** 返回当前锁定剩余秒数；未锁定返回 0。 */
    public long retryAfterSeconds(String key) {
        AttemptState state = attempts.get(key);
        if (state == null || state.lockedUntilNanos() <= 0) {
            return 0;
        }
        long remaining = state.lockedUntilNanos() - System.nanoTime();
        if (remaining <= 0) {
            return 0;
        }
        return (remaining + TimeUnit.SECONDS.toNanos(1) - 1) / TimeUnit.SECONDS.toNanos(1);
    }

    /** 原子累计失败次数；超过窗口后重新统计，达到阈值时写入锁定截止时间。 */
    public void recordFailure(String key) {
        long now = System.nanoTime();
        attempts.compute(
                key,
                (ignored, existing) -> {
                    AttemptState state = existing;
                    if (state == null || windowExpired(state, now)) {
                        state = new AttemptState(0, now, 0);
                    }
                    int failures = state.failures() + 1;
                    long lockedUntil =
                            failures >= MAX_FAILURES ? now + LOCK_NANOS : state.lockedUntilNanos();
                    return new AttemptState(failures, state.windowStartNanos(), lockedUntil);
                });
        if (writes.incrementAndGet() % CLEANUP_INTERVAL == 0) {
            cleanup(now);
        }
    }

    /** 登录成功后清除该键的失败计数与锁定状态。 */
    public void reset(String key) {
        attempts.remove(key);
    }

    private boolean windowExpired(AttemptState state, long now) {
        return now - state.windowStartNanos() >= WINDOW_NANOS && state.lockedUntilNanos() <= now;
    }

    private void cleanup(long now) {
        attempts.entrySet().removeIf(entry -> windowExpired(entry.getValue(), now));
    }

    private record AttemptState(int failures, long windowStartNanos, long lockedUntilNanos) {}
}
