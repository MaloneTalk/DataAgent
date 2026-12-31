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
package io.github.malonetalk.exception;

import lombok.Getter;

/** 携带登录重试元数据的业务异常；供 HTTP 入口把剩余次数与锁定时间返回给登录页。 */
public final class LoginAttemptException extends RuntimeException {

    @Getter private final ErrorResponse errorResponse;
    @Getter private final int remainingAttempts;
    @Getter private final long retryAfterSeconds;

    public LoginAttemptException(
            ErrorResponse errorResponse, int remainingAttempts, long retryAfterSeconds) {
        super(errorResponse.message());
        this.errorResponse = errorResponse;
        this.remainingAttempts = remainingAttempts;
        this.retryAfterSeconds = retryAfterSeconds;
    }
}
