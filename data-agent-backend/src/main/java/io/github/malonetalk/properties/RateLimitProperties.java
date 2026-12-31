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
package io.github.malonetalk.properties;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** 通用令牌桶限流配置；策略按名称复用，本地模式使用 Caffeine 保存每个 key 的 Bucket。 */
@Data
@Component
@ConfigurationProperties(prefix = "rate-limit")
public class RateLimitProperties {

    private Cache cache = new Cache();

    private Map<String, Policy> policies = new LinkedHashMap<>();

    /** 本地 Bucket 缓存上限和空闲过期时间，避免任意 key 无限增长。 */
    @Data
    public static class Cache {
        private long maximumSize = 10_000;
        private Duration expireAfterAccess = Duration.ofMinutes(30);
    }

    /** 单个命名策略的令牌桶配额。 */
    @Data
    public static class Policy {
        private long capacity = 60;
        private Duration window = Duration.ofMinutes(1);
        private String refillMode = "GREEDY";
    }
}
