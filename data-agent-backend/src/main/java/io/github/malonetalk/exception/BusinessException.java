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

import java.util.Optional;
import lombok.Getter;

/** 携带完整错误描述的唯一业务异常；HTTP、SSE 和工具出口复用同一份描述。 */
public final class BusinessException extends RuntimeException {

    /** 返回构造时确定的四字段错误描述，出口无需再次推导状态码或恢复建议。 */
    @Getter private final ErrorResponse errorResponse;

    /** 仅供同包 Builder 构造，底层异常只进入 cause 链，不覆盖对外文案。 */
    BusinessException(ErrorResponse errorResponse, Throwable cause) {
        super(errorResponse.message(), cause);
        this.errorResponse = errorResponse;
    }

    /** 返回稳定业务码，供内部业务分支判断具体失败类型。 */
    public ErrorCode getErrorCode() {
        return errorResponse.errorCode();
    }

    /** 返回已确定的处理建议，保留内部调用方使用 Optional 的约定。 */
    public Optional<String> getHint() {
        return Optional.ofNullable(errorResponse.hint());
    }
}
