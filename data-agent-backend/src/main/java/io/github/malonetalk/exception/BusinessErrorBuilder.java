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

import java.util.Objects;
import lombok.Setter;
import lombok.experimental.Accessors;

/** 按错误类型的默认值构造错误描述或业务异常；每次操作创建独立 Builder，不跨请求共享。 */
@Setter
@Accessors(fluent = true, chain = true)
public final class BusinessErrorBuilder {
    private final ErrorType type;

    /** 覆盖数值状态码；默认使用错误类型声明的状态。 */
    private int code;

    /** 覆盖稳定业务码；传入 null 时在构造结果时恢复类型默认值。 */
    private ErrorCode errorCode;

    /** 覆盖面向调用方的失败原因；null 或空白值使用类型默认描述。 */
    private String message;

    /** 覆盖下一步处理建议；null 或空白值使用类型默认建议。 */
    private String hint;

    /** 保留底层异常供日志诊断；它的消息不会自动进入对外错误描述。 */
    private Throwable cause;

    private BusinessErrorBuilder(ErrorType type) {
        this.type = Objects.requireNonNull(type, "Error type must not be null");
        this.code = type.getCode();
        this.errorCode = type.getErrorCode();
        this.message = type.getMessage();
        this.hint = type.getHint();
    }

    /** 从指定错误类型的默认四字段开始构造，后续只覆盖当前场景需要调整的值。 */
    public static BusinessErrorBuilder forType(ErrorType type) {
        return new BusinessErrorBuilder(type);
    }

    /** 使用同一组上下文参数填充类型的默认 message 和 hint 模板，随后仍可覆盖单个字段。 */
    public BusinessErrorBuilder format(Object... arguments) {
        this.message = type.getMessage().formatted(arguments);
        this.hint = type.getHint().formatted(arguments);
        return this;
    }

    /** 生成不可变错误描述；空业务码和空白文案回退到类型默认值，不包含底层异常。 */
    public ErrorResponse build() {
        return new ErrorResponse(
                code,
                errorCode == null ? type.getErrorCode() : errorCode,
                defaultIfBlank(message, type.getMessage()),
                defaultIfBlank(hint, type.getHint()));
    }

    /** 将当前错误描述封装为唯一的业务异常类型，并保留可选的底层异常链。 */
    public BusinessException toException() {
        return new BusinessException(build(), cause);
    }

    /** 在校验或业务分支中直接抛出已构造的异常；需要返回异常对象时使用 toException。 */
    public void raise() {
        throw toException();
    }

    private static String defaultIfBlank(String value, String defaultValue) {
        return value == null || value.isBlank() ? defaultValue : value;
    }
}
