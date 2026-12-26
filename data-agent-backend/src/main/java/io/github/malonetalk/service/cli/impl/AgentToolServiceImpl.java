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
package io.github.malonetalk.service.cli.impl;

import io.github.malonetalk.common.ToolCallConstants;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.helper.tool.ToolExceptionMapper;
import io.github.malonetalk.infrastructure.cli.AgentToolInvoker;
import io.github.malonetalk.model.bo.AgentToolCallResultBo;
import io.github.malonetalk.model.bo.AgentToolDefinitionBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.ToolResultBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.service.cli.AgentToolService;
import io.github.malonetalk.service.metric.MetricClarificationService;
import io.micrometer.tracing.Tracer;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** 编排外部 Agent 的工具调用、会话上下文和追踪，复用工具调用器的权限检查。 */
@Service
@RequiredArgsConstructor
public class AgentToolServiceImpl implements AgentToolService {
    private final AgentToolInvoker invoker;
    private final MetricClarificationService clarification;
    private final ToolExceptionMapper toolExceptions;
    private final AgentToolContextBuilder contexts;
    private final Tracer tracer;

    @Override
    public List<AgentToolDefinitionBo> listTools() {
        return invoker.list();
    }

    /** 以显式用户和外部会话标识执行工具，记录耗时并返回可选 traceId。 */
    @Override
    public AgentToolCallResultBo callTool(
            String name,
            Map<String, Object> input,
            UserContextBo user,
            Optional<String> externalSessionId) {
        Optional<String> traceId =
                Optional.ofNullable(tracer.currentSpan()).map(span -> span.context().traceId());
        ToolCallContext context = contexts.build(user, externalSessionId);
        // 数据源范围加载也可能失败；先以可信身份建立日志上下文，再在唯一工具边界内加载范围。
        ToolCallContext logContext =
                ToolCallContext.builder()
                        .sessionId(context.sessionId())
                        .userId(user.userId())
                        .build();
        ToolResultBo result =
                toolExceptions.runOperation(
                        name, Optional.of(logContext), () -> invoke(name, input, context));
        return new AgentToolCallResultBo(result, traceId);
    }

    private ToolResultBo invoke(String name, Map<String, Object> input, ToolCallContext context) {
        try {
            return invoker.invoke(name, input, context);
        } catch (BusinessException denied) {
            // 权限切面先于确认事务执行。单独提交撤权清理，原拒绝仍交给工具出口处理。
            if (ToolCallConstants.CONFIRM_METRIC_CHOICE.equals(name)
                    && denied.getErrorCode() == ErrorCode.FORBIDDEN) {
                clarification.clearIfRevoked(context);
            }
            throw denied;
        }
    }
}
