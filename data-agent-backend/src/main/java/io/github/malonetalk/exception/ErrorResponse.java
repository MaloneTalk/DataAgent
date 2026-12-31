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

/** 不可变错误描述：code 为数值状态，errorCode 为业务标识，message 为原因，hint 为下一步操作。 */
public record ErrorResponse(int code, ErrorCode errorCode, String message, String hint) {

    /** 判断响应是否使用服务端错误状态；日志级别还需结合错误码和原始故障原因。 */
    public boolean isServerError() {
        return code >= 500 && code < 600;
    }
}
