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
package io.github.malonetalk.model.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.github.malonetalk.exception.ErrorResponse;
import java.io.Serializable;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.http.HttpStatus;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ResultVo<T extends BaseVo> implements Serializable {

    /** HTTP 状态对应的数字码；成功响应固定为 200。 */
    private Integer code;

    /** 稳定的业务错误标识，供客户端判断失败类型。 */
    private String errorCode;

    /** 面向用户说明本次操作失败的原因。 */
    private String message;

    /** 错误恢复建议；成功响应不输出此字段。 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String hint;

    private T data;

    public static <T extends BaseVo> ResultVo<T> success(T data) {
        return new ResultVo<>(HttpStatus.OK.value(), null, "success", null, data);
    }

    public static <T extends BaseVo> ResultVo<T> success() {
        return success(null);
    }

    /** 复制已构造的完整错误描述，不重新选择状态或文案；错误响应的 data 恒为 null。 */
    public static <T extends BaseVo> ResultVo<T> error(ErrorResponse error) {
        return error(error, null);
    }

    /** 字段校验失败保留 data 中的错误数组。 */
    public static <T extends BaseVo> ResultVo<T> error(ErrorResponse error, T data) {
        return new ResultVo<>(
                error.code(), error.errorCode().name(), error.message(), error.hint(), data);
    }
}
