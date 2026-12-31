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
package io.github.malonetalk.utils;

import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import java.util.Collection;

/** 请求边界断言工具：参数不满足前置条件时统一抛出 BAD_REQUEST 业务异常。 */
public final class RequestAssertUtils {

    private RequestAssertUtils() {}

    /** 要求参数已提供；仅 null 会以给定提示抛出 BAD_REQUEST，不校验空串或空集合。 */
    public static void requireNonNull(Object value, String message) {
        if (value == null) {
            BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST).message(message).raise();
        }
    }

    /** 要求整数已提供且不小于零；null 或负数会以给定提示抛出 BAD_REQUEST。 */
    public static void requireNonNegative(Integer value, String message) {
        if (value == null || value < 0) {
            BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST).message(message).raise();
        }
    }

    /** 要求文本不是 null 或纯空白，并返回 trim 后的文本；不满足时抛出 BAD_REQUEST。 */
    public static String requireNotBlank(String value, String message) {
        if (value == null || value.isBlank()) {
            BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST).message(message).raise();
        }
        return value.trim();
    }

    /** 要求集合已提供且至少有一个元素；null 或空集合抛出 BAD_REQUEST，不检查元素内容。 */
    public static void requireNotEmpty(Collection<?> value, String message) {
        if (value == null || value.isEmpty()) {
            BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST).message(message).raise();
        }
    }
}
