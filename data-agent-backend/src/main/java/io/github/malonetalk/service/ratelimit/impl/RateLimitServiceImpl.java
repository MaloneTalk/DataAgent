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
package io.github.malonetalk.service.ratelimit.impl;

import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.service.ratelimit.RateLimitService;
import io.github.malonetalk.spi.ratelimit.RateLimitResultBo;
import io.github.malonetalk.spi.ratelimit.RateLimiter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class RateLimitServiceImpl implements RateLimitService {

    private final RateLimiter rateLimiter;

    @Override
    public void requireAllowed(String policyName, String subject) {
        RateLimitResultBo result = rateLimiter.tryAcquire(policyName, subject);
        if (!result.allowed()) {
            throw BusinessErrorBuilder.forType(ErrorType.REQUEST_RATE_LIMITED).toException();
        }
    }
}
