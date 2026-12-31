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
package io.github.malonetalk.infrastructure.ratelimit;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.properties.RateLimitProperties;
import io.github.malonetalk.spi.ratelimit.RateLimitResultBo;
import io.github.malonetalk.spi.ratelimit.RateLimiter;
import java.time.Duration;
import java.util.Locale;
import org.springframework.stereotype.Component;

/** Bucket4j 单实例内存限流；使用 Caffeine 按策略+主体缓存令牌桶并自动淘汰空闲 key。 */
@Component
public class LocalBucket4jRateLimiter implements RateLimiter {

    private static final long NANOS_PER_SECOND = 1_000_000_000L;

    private final RateLimitProperties properties;
    private final Cache<String, Bucket> buckets;

    public LocalBucket4jRateLimiter(RateLimitProperties properties) {
        this.properties = properties;
        RateLimitProperties.Cache cache = properties.getCache();
        long maximumSize = cache == null ? 10_000 : Math.max(1, cache.getMaximumSize());
        Duration expireAfterAccess =
                cache == null || cache.getExpireAfterAccess() == null
                        ? Duration.ofMinutes(30)
                        : cache.getExpireAfterAccess();
        this.buckets =
                Caffeine.newBuilder()
                        .maximumSize(maximumSize)
                        .expireAfterAccess(expireAfterAccess)
                        .build();
    }

    @Override
    public RateLimitResultBo tryAcquire(String policyName, String subject) {
        String normalizedPolicy = normalize(policyName);
        RateLimitProperties.Policy policy = properties.getPolicies().get(normalizedPolicy);
        if (policy == null) {
            throw BusinessErrorBuilder.forType(ErrorType.OPERATION_FAILED)
                    .message("Rate limit policy not configured: " + normalizedPolicy)
                    .toException();
        }
        String key = normalizedPolicy + ":" + (subject == null ? "-" : subject);
        Bucket bucket = buckets.get(key, ignored -> createBucket(policy));
        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);
        long retryAfterSeconds =
                probe.isConsumed() ? 0 : retryAfterSeconds(probe.getNanosToWaitForRefill());
        return new RateLimitResultBo(
                probe.isConsumed(), probe.getRemainingTokens(), retryAfterSeconds);
    }

    private Bucket createBucket(RateLimitProperties.Policy policy) {
        long capacity = Math.max(1, policy.getCapacity());
        Duration window =
                policy.getWindow() == null || policy.getWindow().isZero()
                        ? Duration.ofMinutes(1)
                        : policy.getWindow();
        Bandwidth bandwidth =
                "INTERVALLY".equalsIgnoreCase(normalize(policy.getRefillMode()))
                        ? Bandwidth.builder()
                                .capacity(capacity)
                                .refillIntervally(capacity, window)
                                .build()
                        : Bandwidth.builder()
                                .capacity(capacity)
                                .refillGreedy(capacity, window)
                                .build();
        return Bucket.builder().addLimit(bandwidth).build();
    }

    private long retryAfterSeconds(long nanos) {
        if (nanos <= 0) {
            return 1;
        }
        return Math.max(1, (nanos + NANOS_PER_SECOND - 1) / NANOS_PER_SECOND);
    }

    private String normalize(String value) {
        return value == null ? "" : value.strip().toLowerCase(Locale.ROOT);
    }
}
