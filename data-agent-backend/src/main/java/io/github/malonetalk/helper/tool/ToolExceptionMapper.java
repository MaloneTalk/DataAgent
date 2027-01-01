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
package io.github.malonetalk.helper.tool;

import io.agentscope.core.tool.ToolSuspendException;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.exception.ErrorResponse;
import io.github.malonetalk.exception.ExceptionResponseMapper;
import io.github.malonetalk.model.bo.AgentErrorBo;
import io.github.malonetalk.model.bo.QuerySnapshotBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.ToolResultBo;
import io.github.malonetalk.utils.LogValueUtils;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.event.Level;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectWriter;
import tools.jackson.databind.json.JsonMapper;

/** 将工具异常统一转换为模型文本和错误元数据，使模型与客户端获得相同的失败原因和处理建议。 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ToolExceptionMapper {

    public static final String METADATA_CODE = "code";
    public static final String METADATA_ERROR_CODE = "errorCode";
    public static final String METADATA_ERROR_MESSAGE = "message";
    public static final String METADATA_ERROR_HINT = "hint";

    /** 内置 Agent 工具因二次验证挂起时写入 reason 的协议前缀，后接业务错误码。 */
    public static final String SECOND_FACTOR_SUSPEND_PREFIX = "SECOND_FACTOR:";

    // 错误契约仅包含标量字段；固定写入器避免响应配置改变模型接收的结构，且可安全并发复用。
    private static final ObjectWriter ERROR_WRITER =
            JsonMapper.builder().build().writerFor(AgentErrorBo.class);

    private final ExceptionResponseMapper exceptionResponseMapper;

    /** 在 REST 或 SDK 的实际调用边界记录工具结果；失败返回值和交互挂起均不记为成功。 */
    public ToolResultBo runOperation(
            String toolName, Optional<ToolCallContext> context, ToolAction action) {
        String operation =
                "operation=tool.invoke tool=%s userId=%s sessionId=%s"
                        .formatted(
                                LogValueUtils.identifier(toolName),
                                LogValueUtils.identifier(context.map(ToolCallContext::userId)),
                                LogValueUtils.identifier(context.map(ToolCallContext::sessionId)));
        long startedAt = System.nanoTime();
        try {
            ToolResultBo result = action.run();
            if (!Boolean.FALSE.equals(result.metadata().get("success"))) {
                var reference = result.metadata().get(QuerySnapshotBo.METADATA_KEY);
                String resource =
                        reference instanceof Map<?, ?> snapshot
                                ? " resultId=" + LogValueUtils.identifier(snapshot.get("resultId"))
                                : "";
                String outcome =
                        result.metadata().containsKey("cancelled") ? "cancelled" : "confirmed";
                if (result.metadata().get(outcome) instanceof Boolean accepted) {
                    // 拒绝过期确认时仍需正常返回，以便客户端重新检索。
                    log.atLevel(accepted ? Level.INFO : Level.WARN)
                            .log(
                                    "{} {}={} durationMs={}",
                                    operation,
                                    outcome,
                                    accepted,
                                    (System.nanoTime() - startedAt) / 1_000_000);
                    return result;
                }
                if (result.metadata().containsKey("lookupStatus")) {
                    resource =
                            " datasourceId="
                                    + LogValueUtils.identifier(
                                            result.metadata().get("datasourceId"))
                                    + " lookupStatus="
                                    + LogValueUtils.identifier(
                                            result.metadata().get("lookupStatus"));
                }
                log.info(
                        "{}{} outcome=completed durationMs={}",
                        operation,
                        resource,
                        (System.nanoTime() - startedAt) / 1_000_000);
            }
            return result;
        } catch (BusinessException exception) {
            boolean secondFactor =
                    context.map(ToolCallContext::suspendOnSecondFactor).orElse(false)
                            && isSecondFactorError(exception);
            if (secondFactor) {
                throw new ToolSuspendException(
                        SECOND_FACTOR_SUSPEND_PREFIX + exception.getErrorCode().name());
            }
            ErrorResponse errorResponse = exceptionResponseMapper.resolve(exception);
            String logContext =
                    operation + " durationMs=" + (System.nanoTime() - startedAt) / 1_000_000;
            exceptionResponseMapper.logMapped(log, exception, errorResponse, logContext);
            return failure(errorResponse);
        } catch (ToolSuspendException exception) {
            // 挂起不是错误：交给 agentscope 走 ask_user/ask_caliber 恢复流程，吞掉会破坏交互语义。
            log.info(
                    "{} outcome=waiting durationMs={}",
                    operation,
                    (System.nanoTime() - startedAt) / 1_000_000);
            throw exception;
        } catch (Exception exception) {
            ErrorResponse errorResponse = exceptionResponseMapper.resolve(exception);
            String logContext =
                    operation + " durationMs=" + (System.nanoTime() - startedAt) / 1_000_000;
            exceptionResponseMapper.logMapped(log, exception, errorResponse, logContext);
            return failure(errorResponse);
        }
    }

    private static boolean isSecondFactorError(BusinessException exception) {
        return exception.getErrorCode() == ErrorCode.SECOND_FACTOR_REQUIRED
                || exception.getErrorCode() == ErrorCode.SECOND_FACTOR_SETUP_REQUIRED;
    }

    /** 将异常或显式失败结果输出为同一错误契约，保留 success=false 供现有工具消费者识别。 */
    public ToolResultBo failure(ErrorResponse errorResponse) {
        AgentErrorBo error =
                new AgentErrorBo(
                        errorResponse.code(),
                        errorResponse.errorCode().name(),
                        errorResponse.message(),
                        errorResponse.hint());
        return new ToolResultBo(
                ERROR_WRITER.writeValueAsString(error),
                Map.of(
                        METADATA_CODE,
                        error.code(),
                        METADATA_ERROR_CODE,
                        error.errorCode(),
                        METADATA_ERROR_MESSAGE,
                        error.message(),
                        METADATA_ERROR_HINT,
                        error.hint(),
                        "success",
                        false));
    }

    /** 允许工具实现保留受检异常，由统一入口负责映射和记录。 */
    @FunctionalInterface
    public interface ToolAction {
        /** 执行工具业务并返回结果，失败时抛出原异常以保留错误分类。 */
        ToolResultBo run() throws Exception;
    }
}
