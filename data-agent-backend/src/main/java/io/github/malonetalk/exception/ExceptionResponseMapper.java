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

import io.agentscope.core.model.DashScopeHttpClient.DashScopeHttpException;
import io.agentscope.core.model.ModelException;
import io.agentscope.core.model.OllamaHttpClient.OllamaHttpException;
import io.agentscope.core.model.exception.AuthenticationException;
import io.agentscope.core.model.exception.OpenAIException;
import io.agentscope.core.model.transport.HttpTransportException;
import java.io.IOException;
import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.sql.SQLSyntaxErrorException;
import java.sql.SQLTimeoutException;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.TimeoutException;
import lombok.extern.slf4j.Slf4j;
import org.apache.ibatis.exceptions.PersistenceException;
import org.slf4j.Logger;
import org.slf4j.event.Level;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.stereotype.Component;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** 识别已有异常的错误类型，交由公共 Builder 组装；已构建的业务异常直接复用完整错误信息。 */
@Component
@Slf4j
public class ExceptionResponseMapper {

    private static final Set<Integer> SCHEMA_DRIFT_ERROR_CODES = Set.of(1054, 1146);
    private static final Set<String> SCHEMA_DRIFT_SQL_STATES = Set.of("42S22", "42S02");

    /** 统一异常映射入口；沿 cause 链逐层识别，被框架包装过的异常仍能保留原 ErrorCode。 */
    public ErrorResponse resolve(Throwable exception) {
        ErrorResponse fallback = null;
        for (Throwable current = exception; current != null; current = current.getCause()) {
            ErrorResponse mapped = map(current);
            if (mapped != null) {
                if (Set.of(
                                        ErrorCode.MODEL_EXECUTION_FAILED,
                                        ErrorCode.DATA_ACCESS_FAILED,
                                        ErrorCode.DATA_SERVICE_UNAVAILABLE,
                                        ErrorCode.SQL_EXECUTION_FAILED,
                                        ErrorCode.BAD_REQUEST)
                                .contains(mapped.errorCode())
                        && !(current instanceof BusinessException)) {
                    if (fallback == null) fallback = mapped;
                    continue;
                }
                return mapped;
            }
        }
        return fallback == null
                ? BusinessErrorBuilder.forType(ErrorType.INTERNAL_ERROR).build()
                : fallback;
    }

    /** 识别单层异常；认不出返回 null，由 resolve 继续沿 cause 链查找。 */
    private ErrorResponse map(Throwable current) {
        if (current instanceof BusinessException businessException) {
            return businessException.getErrorResponse();
        }
        if (current instanceof LoginAttemptException loginAttemptException) {
            return loginAttemptException.getErrorResponse();
        }
        if (current instanceof AuthenticationException) {
            return BusinessErrorBuilder.forType(ErrorType.MODEL_AUTHENTICATION_FAILED).build();
        }
        if (current instanceof CancellationException || current instanceof InterruptedException) {
            return BusinessErrorBuilder.forType(ErrorType.REQUEST_CANCELLED).build();
        }
        if (current instanceof SQLException sqlException) {
            return BusinessErrorBuilder.forType(ErrorType.defaultFor(sqlErrorCode(sqlException)))
                    .build();
        }
        // 只识别 MyBatis/Spring 管理库的结构漂移；用户数据源 SQL 已由 SqlExecutor 包装为 BusinessException。
        // MyBatis-Plus 部分默认方法绕过 Spring 异常转换，直接抛出包含 SQLException 的 PersistenceException。
        if (isSchemaDriftException(current) && !containsBusinessException(current)) {
            return BusinessErrorBuilder.forType(ErrorType.SCHEMA_UPGRADE_REQUIRED).build();
        }
        if (current instanceof QueryTimeoutException)
            return BusinessErrorBuilder.forType(ErrorType.QUERY_TIMEOUT).build();
        if (current instanceof TimeoutException
                || current instanceof SocketTimeoutException
                || current instanceof HttpTimeoutException)
            return BusinessErrorBuilder.forType(ErrorType.REQUEST_TIMEOUT).build();
        if (current instanceof ModelException
                || current instanceof OpenAIException
                || current instanceof DashScopeHttpException
                || current instanceof OllamaHttpException
                || current instanceof HttpTransportException) {
            Integer status = null;
            if (current instanceof OpenAIException e) status = e.getStatusCode();
            else if (current instanceof DashScopeHttpException e) status = e.getStatusCode();
            else if (current instanceof OllamaHttpException e) status = e.getStatusCode();
            else if (current instanceof HttpTransportException e) status = e.getStatusCode();
            if (Integer.valueOf(408).equals(status) || Integer.valueOf(504).equals(status))
                return BusinessErrorBuilder.forType(ErrorType.REQUEST_TIMEOUT).build();
            return BusinessErrorBuilder.forType(ErrorType.MODEL_EXECUTION_FAILED).build();
        }
        // Multipart limits are enforced before controller validation runs.
        if (current instanceof MaxUploadSizeExceededException) {
            return BusinessErrorBuilder.forType(ErrorType.PAYLOAD_TOO_LARGE).build();
        }
        if (current instanceof IllegalArgumentException) {
            // 未迁移的裸参数断言统一视为请求参数错误，避免落成 500；
            // 原始 message 可能含连接串等内部细节，只进日志不进响应体。
            log.debug("IllegalArgumentException mapped to BAD_REQUEST: {}", current.getMessage());
            return BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST).build();
        }
        if (current instanceof DataIntegrityViolationException) {
            return BusinessErrorBuilder.forType(ErrorType.DATA_CONFLICT).build();
        }
        if (current instanceof TransientDataAccessException) {
            return BusinessErrorBuilder.forType(ErrorType.DATA_SERVICE_UNAVAILABLE).build();
        }
        if (current instanceof DataAccessException) {
            return BusinessErrorBuilder.forType(ErrorType.DATA_ACCESS_FAILED).build();
        }
        if (current instanceof NoResourceFoundException) {
            return BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND).build();
        }
        if (current instanceof HttpRequestMethodNotSupportedException) {
            return BusinessErrorBuilder.forType(ErrorType.METHOD_NOT_ALLOWED).build();
        }
        if (current instanceof HttpMediaTypeNotSupportedException) {
            return BusinessErrorBuilder.forType(ErrorType.UNSUPPORTED_MEDIA_TYPE).build();
        }
        if (current instanceof HttpMediaTypeNotAcceptableException) {
            return BusinessErrorBuilder.forType(ErrorType.NOT_ACCEPTABLE).build();
        }
        return null;
    }

    private static boolean containsBusinessException(Throwable exception) {
        for (Throwable current = exception; current != null; current = current.getCause()) {
            if (current instanceof BusinessException) return true;
        }
        return false;
    }

    private static boolean isSchemaDriftException(Throwable exception) {
        if (exception instanceof BadSqlGrammarException badSqlGrammarException) {
            return isSchemaDrift(badSqlGrammarException.getMostSpecificCause());
        }
        if (exception instanceof PersistenceException persistenceException) {
            for (Throwable cause = persistenceException.getCause();
                    cause != null;
                    cause = cause.getCause()) {
                if (cause instanceof SQLException sqlException) {
                    return isSchemaDrift(sqlException);
                }
            }
        }
        return false;
    }

    private static boolean isSchemaDrift(Throwable exception) {
        if (!(exception instanceof SQLException sqlException)) return false;
        String state = sqlException.getSQLState();
        return SCHEMA_DRIFT_ERROR_CODES.contains(sqlException.getErrorCode())
                || (state != null && SCHEMA_DRIFT_SQL_STATES.contains(state));
    }

    /** 依据 SQLState、厂商错误码与关联异常区分超时、取消、权限和语法错误。 */
    public static ErrorCode sqlErrorCode(SQLException exception) {
        // SQLException's iterator includes both causes and chained SQL exceptions.
        for (Throwable current : exception) {
            if (current instanceof SQLTimeoutException
                    || current instanceof SocketTimeoutException
                    || current instanceof HttpTimeoutException
                    || current instanceof TimeoutException) return ErrorCode.QUERY_TIMEOUT;
            if (!(current instanceof SQLException sqlException)) continue;
            String state = sqlException.getSQLState() == null ? "" : sqlException.getSQLState();
            int code = sqlException.getErrorCode();
            if (state.startsWith("HYT") || Set.of(1205, 3024).contains(code))
                return ErrorCode.QUERY_TIMEOUT;
            if (state.startsWith("28")
                    || state.equals("42501")
                    || Set.of(1044, 1045, 1142, 1143, 1227).contains(code))
                return ErrorCode.FORBIDDEN;
            if (current instanceof SQLFeatureNotSupportedException
                    || state.startsWith("0A")
                    || current instanceof SQLSyntaxErrorException
                    || state.startsWith("42")) return ErrorCode.SQL_SYNTAX_UNSUPPORTED;
            if (state.equals("57014") || state.equals("70100") || code == 1317)
                return ErrorCode.REQUEST_CANCELLED;
        }
        return ErrorCode.SQL_EXECUTION_FAILED;
    }

    /** 在最终异常出口统一分级：正常取消记 INFO，预期拒绝记 WARN，系统故障记 ERROR 和原始堆栈。 */
    public void logMapped(Logger logger, Throwable exception, ErrorResponse errorResponse) {
        logMapped(logger, exception, errorResponse, "Mapped");
    }

    /** 记录操作或任务上下文；摘要仅包含结果和错误码，避免输出可能带有 SQL 或用户输入的错误文案。 */
    public void logMapped(
            Logger logger, Throwable exception, ErrorResponse errorResponse, String context) {
        Level level = logLevel(exception, errorResponse);
        if (level == Level.ERROR) {
            logger.error(
                    "{} outcome=failed, errorCode={}",
                    context,
                    errorResponse.errorCode(),
                    errorForLog(exception, errorResponse.errorCode()));
        } else if (level == Level.INFO) {
            logger.info("{} outcome=cancelled, errorCode={}", context, errorResponse.errorCode());
        } else {
            logger.warn("{} outcome=failed, errorCode={}", context, errorResponse.errorCode());
        }
    }

    /** JDBC 驱动及其包装异常的消息可能包含 SQL、隐藏列或绑定值。仅对日志副本脱敏，原异常仍用于映射和分级。 */
    private static Throwable errorForLog(Throwable exception, ErrorCode code) {
        if (code == ErrorCode.SQL_EXECUTION_FAILED
                || code == ErrorCode.SQL_TERMINATION_UNCONFIRMED
                || containsDatabaseFailure(
                        exception, Collections.newSetFromMap(new IdentityHashMap<>())))
            return traceWithoutMessages(exception, new IdentityHashMap<>());
        return exception;
    }

    private static boolean containsDatabaseFailure(Throwable failure, Set<Throwable> seen) {
        if (!seen.add(failure)) return false;
        if (failure instanceof SQLException
                || failure instanceof DataAccessException
                || failure instanceof PersistenceException) return true;
        if (failure.getCause() != null && containsDatabaseFailure(failure.getCause(), seen))
            return true;
        for (var suppressed : failure.getSuppressed()) {
            if (containsDatabaseFailure(suppressed, seen)) return true;
        }
        return false;
    }

    /** 保留异常类型和原始栈帧。关闭 JDBC 资源时的附加异常也可能携带敏感信息，并可能与主异常相互引用。 */
    private static Throwable traceWithoutMessages(
            Throwable failure, Map<Throwable, Throwable> copies) {
        var existing = copies.get(failure);
        if (existing != null) return existing;
        var type = failure.getClass().getName();
        if (failure instanceof SQLException sql) type += " vendorCode=" + sql.getErrorCode();
        var copy = new Throwable(type);
        copies.put(failure, copy);
        copy.setStackTrace(failure.getStackTrace());
        if (failure.getCause() != null)
            copy.initCause(traceWithoutMessages(failure.getCause(), copies));
        for (var suppressed : failure.getSuppressed()) {
            copy.addSuppressed(traceWithoutMessages(suppressed, copies));
        }
        return copy;
    }

    /** 错误语义优先于 HTTP 状态；执行预算耗尽与外部依赖超时必须分开处理。 */
    private Level logLevel(Throwable exception, ErrorResponse errorResponse) {
        return switch (errorResponse.errorCode()) {
            case SQL_TERMINATION_UNCONFIRMED -> Level.ERROR;
            case REQUEST_CANCELLED -> Level.INFO;
            case REQUEST_TIMEOUT, QUERY_TIMEOUT, PYTHON_EXECUTION_FAILED ->
                    hasDependencyFailure(exception) ? Level.ERROR : Level.WARN;
            default -> errorResponse.isServerError() ? Level.ERROR : Level.WARN;
        };
    }

    /** 保留网络、文件和连接故障的严重级别，不把明确的查询或计算时限当作系统故障。 */
    private boolean hasDependencyFailure(Throwable exception) {
        for (Throwable current = exception; current != null; current = current.getCause()) {
            if (current instanceof IOException
                    || current instanceof HttpTransportException
                    || current instanceof ModelException
                    || current instanceof OpenAIException
                    || current instanceof DashScopeHttpException
                    || current instanceof OllamaHttpException
                    || (current instanceof DataAccessException
                            && !(current instanceof QueryTimeoutException))) return true;
            if (current instanceof SQLException sqlException) {
                for (Throwable detail : sqlException) {
                    if (detail instanceof IOException
                            || (detail instanceof SQLException sql
                                    && sql.getSQLState() != null
                                    && sql.getSQLState().startsWith("08"))) return true;
                }
            }
        }
        return false;
    }
}
