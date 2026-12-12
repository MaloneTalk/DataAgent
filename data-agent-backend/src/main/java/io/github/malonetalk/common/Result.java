/*
 * Copyright (C) 2026 github.com/MaloneTalk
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
package io.github.malonetalk.common;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.github.malonetalk.exception.ErrorResponse;
import java.io.Serializable;
import lombok.Data;
import org.springframework.http.HttpStatus;

/** 兼容旧 API 的响应体；字段校验仍通过 data 返回错误列表，错误字段与 ResultVo 保持一致。 */
@Data
@Deprecated
public class Result<T> implements Serializable {

    private Integer code;
    private String errorCode;
    private String message;

    /** 错误恢复建议；成功响应不输出此字段。 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String hint;

    private T data;

    public Result() {}

    public Result(Integer code, String message) {
        this.code = code;
        this.message = message;
    }

    public Result(Integer code, String message, T data) {
        this.code = code;
        this.message = message;
        this.data = data;
    }

    public Result(Integer code, String errorCode, String message, T data) {
        this.code = code;
        this.errorCode = errorCode;
        this.message = message;
        this.data = data;
    }

    public static <T> Result<T> success() {
        return new Result<>(HttpStatus.OK.value(), "success");
    }

    public static <T> Result<T> success(T data) {
        return new Result<>(HttpStatus.OK.value(), "success", data);
    }

    public static <T> Result<T> success(String message, T data) {
        return new Result<>(200, message, data);
    }

    /** 复制已构造的完整错误描述；data 仍可承载旧 API 的字段校验列表。 */
    public static <T> Result<T> error(ErrorResponse error, T data) {
        Result<T> result =
                new Result<>(error.code(), error.errorCode().name(), error.message(), data);
        result.setHint(error.hint());
        return result;
    }
}
