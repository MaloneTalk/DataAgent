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

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.http.HttpStatus;

/** 错误响应使用的数字状态常量；值沿用 Spring HTTP 定义，工具和 SSE 仅将其作为错误分类。 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ErrorStatusCodes {
    /** 与 HTTP BAD_REQUEST 状态保持一致。 */
    public static final int BAD_REQUEST = HttpStatus.BAD_REQUEST.value();

    /** 与 HTTP UNAUTHORIZED 状态保持一致。 */
    public static final int UNAUTHORIZED = HttpStatus.UNAUTHORIZED.value();

    /** 与 HTTP NOT_FOUND 状态保持一致。 */
    public static final int NOT_FOUND = HttpStatus.NOT_FOUND.value();

    /** 与 HTTP FORBIDDEN 状态保持一致。 */
    public static final int FORBIDDEN = HttpStatus.FORBIDDEN.value();

    /** 与 HTTP CONFLICT 状态保持一致。 */
    public static final int CONFLICT = HttpStatus.CONFLICT.value();

    /** 与 HTTP GATEWAY_TIMEOUT 状态保持一致。 */
    public static final int GATEWAY_TIMEOUT = HttpStatus.GATEWAY_TIMEOUT.value();

    /** 与 HTTP TOO_MANY_REQUESTS 状态保持一致。 */
    public static final int TOO_MANY_REQUESTS = HttpStatus.TOO_MANY_REQUESTS.value();

    /** 与 HTTP SERVICE_UNAVAILABLE 状态保持一致。 */
    public static final int SERVICE_UNAVAILABLE = HttpStatus.SERVICE_UNAVAILABLE.value();

    /** 与 HTTP UPGRADE_REQUIRED 状态保持一致。 */
    public static final int UPGRADE_REQUIRED = HttpStatus.UPGRADE_REQUIRED.value();

    /** 与 HTTP BAD_GATEWAY 状态保持一致。 */
    public static final int BAD_GATEWAY = HttpStatus.BAD_GATEWAY.value();

    /** 与 HTTP METHOD_NOT_ALLOWED 状态保持一致。 */
    public static final int METHOD_NOT_ALLOWED = HttpStatus.METHOD_NOT_ALLOWED.value();

    /** 与 HTTP UNSUPPORTED_MEDIA_TYPE 状态保持一致。 */
    public static final int UNSUPPORTED_MEDIA_TYPE = HttpStatus.UNSUPPORTED_MEDIA_TYPE.value();

    /** 与 HTTP NOT_ACCEPTABLE 状态保持一致。 */
    public static final int NOT_ACCEPTABLE = HttpStatus.NOT_ACCEPTABLE.value();

    /** 与 HTTP PAYLOAD_TOO_LARGE 状态保持一致。 */
    public static final int PAYLOAD_TOO_LARGE = HttpStatus.PAYLOAD_TOO_LARGE.value();

    /** 与 HTTP INTERNAL_SERVER_ERROR 状态保持一致。 */
    public static final int INTERNAL_SERVER_ERROR = HttpStatus.INTERNAL_SERVER_ERROR.value();
}
