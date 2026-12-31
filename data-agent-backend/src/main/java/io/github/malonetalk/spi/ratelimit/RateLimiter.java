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
package io.github.malonetalk.spi.ratelimit;

/** 通用限流契约；调用方只传策略名和限流主体，不感知 Bucket4j 或本地/Redis 实现。 */
public interface RateLimiter {

    /** 消耗指定策略下 subject 的一次配额，返回是否放行及重试信息。 */
    RateLimitResultBo tryAcquire(String policyName, String subject);
}
