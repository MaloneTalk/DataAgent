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
package io.github.malonetalk.controller.advice;

import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorResponse;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.exception.ExceptionResponseMapper;
import io.github.malonetalk.exception.LoginAttemptException;
import io.github.malonetalk.model.bo.FieldValidationError;
import io.github.malonetalk.model.vo.BaseVo;
import io.github.malonetalk.model.vo.ListVo;
import io.github.malonetalk.model.vo.LoginAttemptVo;
import io.github.malonetalk.model.vo.ResultVo;
import jakarta.validation.ConstraintViolationException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * HTTP 全局异常处理入口，统一输出数字 code、业务 errorCode、失败原因 message 和恢复建议 hint。
 *
 */
@RestControllerAdvice
@Slf4j
@RequiredArgsConstructor
public class GlobalExceptionHandler {

    private static final String INVALID_REQUEST_PARAMETERS = "Invalid request parameters.";

    private final ExceptionResponseMapper exceptionResponseMapper;

    @ExceptionHandler({
        MethodArgumentTypeMismatchException.class,
        MissingServletRequestParameterException.class,
        ServletRequestBindingException.class,
        HttpMessageNotReadableException.class
    })
    public ResponseEntity<ResultVo<BaseVo>> handleBadRequest(Exception exception) {
        ErrorResponse error =
                BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                        .message(resolveBadRequestMessage(exception))
                        .build();
        exceptionResponseMapper.logMapped(log, exception, error, "operation=http.request");
        return response(error);
    }

    /** Bean Validation 的字段错误返回 VALIDATION_FAILED，并把字段错误放入 data。 */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ResultVo<ListVo<FieldValidationError>>> handleMethodArgumentNotValid(
            MethodArgumentNotValidException exception) {
        return validationResponse(exception, toFieldValidationErrors(exception.getBindingResult()));
    }

    /** 表单或查询参数绑定错误同样按字段校验失败返回。 */
    @ExceptionHandler(BindException.class)
    public ResponseEntity<ResultVo<ListVo<FieldValidationError>>> handleBindException(
            BindException exception) {
        return validationResponse(exception, toFieldValidationErrors(exception.getBindingResult()));
    }

    /** 方法参数上的约束校验失败需要从 propertyPath 中提取最后一级字段名。 */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ResultVo<ListVo<FieldValidationError>>> handleConstraintViolation(
            ConstraintViolationException exception) {
        List<FieldValidationError> errors =
                exception.getConstraintViolations().stream()
                        .map(
                                violation ->
                                        new FieldValidationError(
                                                resolveConstraintField(
                                                        violation.getPropertyPath().toString()),
                                                violation.getMessage()))
                        .toList();
        return validationResponse(exception, errors);
    }

    /** 登录失败保留剩余尝试次数或锁定秒数，供登录页显示提示和倒计时。 */
    @ExceptionHandler(LoginAttemptException.class)
    public ResponseEntity<ResultVo<BaseVo>> handleLoginAttempt(LoginAttemptException exception) {
        ErrorResponse errorResponse = exception.getErrorResponse();
        exceptionResponseMapper.logMapped(log, exception, errorResponse, "operation=http.request");
        return ResponseEntity.status(errorResponse.code())
                .body(
                        ResultVo.<BaseVo>error(
                                errorResponse,
                                new LoginAttemptVo(
                                        exception.getRemainingAttempts(),
                                        exception.getRetryAfterSeconds())));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ResultVo<BaseVo>> handleException(Exception exception) {
        ErrorResponse errorResponse = exceptionResponseMapper.resolve(exception);
        exceptionResponseMapper.logMapped(log, exception, errorResponse, "operation=http.request");
        return response(errorResponse);
    }

    private String resolveBadRequestMessage(Exception exception) {
        if (exception instanceof HttpMessageNotReadableException) {
            return "Malformed request body.";
        }
        if (exception instanceof MethodArgumentTypeMismatchException typeMismatch) {
            // 转换异常消息含内部类型名（如 java.lang.Long），对外只暴露参数名。
            return "Invalid value for parameter '" + typeMismatch.getName() + "'.";
        }
        return exception.getMessage() == null ? INVALID_REQUEST_PARAMETERS : exception.getMessage();
    }

    /** 字段校验响应使用第一条错误作为主 message，完整字段错误列表放在 data。 */
    private ResponseEntity<ResultVo<ListVo<FieldValidationError>>> validationResponse(
            Exception exception, List<FieldValidationError> errors) {
        String message =
                errors.stream()
                        .findFirst()
                        .map(FieldValidationError::message)
                        .orElse(INVALID_REQUEST_PARAMETERS);
        ErrorResponse error =
                BusinessErrorBuilder.forType(ErrorType.VALIDATION_FAILED).message(message).build();
        exceptionResponseMapper.logMapped(log, exception, error, "operation=http.request");
        return ResponseEntity.status(error.code())
                .body(ResultVo.error(error, new ListVo<>(errors)));
    }

    /** 将 Spring BindingResult 转为前端稳定消费的字段错误结构。 */
    private List<FieldValidationError> toFieldValidationErrors(BindingResult bindingResult) {
        return bindingResult.getAllErrors().stream().map(this::toFieldValidationError).toList();
    }

    /** FieldError 使用字段名，ObjectError 回退到对象名。 */
    private FieldValidationError toFieldValidationError(ObjectError error) {
        String field =
                error instanceof FieldError fieldError
                        ? fieldError.getField()
                        : error.getObjectName();
        String message =
                error.getDefaultMessage() == null
                        ? INVALID_REQUEST_PARAMETERS
                        : error.getDefaultMessage();
        return new FieldValidationError(field, message);
    }

    /** ConstraintViolation 的路径形如 "tableName"（参数直接约束）或 "arg0.address.city"（嵌套 DTO），
     *  去掉第一段参数/方法前缀，保留嵌套字段路径供前端定位。 */
    private String resolveConstraintField(String propertyPath) {
        int separatorIndex = propertyPath.indexOf('.');
        if (separatorIndex < 0 || separatorIndex == propertyPath.length() - 1) {
            return propertyPath;
        }
        return propertyPath.substring(separatorIndex + 1);
    }

    /** 最终响应出口：HTTP 状态、业务错误码、失败原因与恢复建议使用同一次异常映射的结果。 */
    private ResponseEntity<ResultVo<BaseVo>> response(ErrorResponse errorResponse) {
        return ResponseEntity.status(errorResponse.code())
                .body(ResultVo.<BaseVo>error(errorResponse));
    }
}
