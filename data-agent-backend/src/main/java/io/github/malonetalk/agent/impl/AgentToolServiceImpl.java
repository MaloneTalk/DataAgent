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
package io.github.malonetalk.agent.impl;

import io.github.malonetalk.agent.AgentToolService;
import io.github.malonetalk.agent.tools.AgentToolInvoker;
import io.github.malonetalk.agent.tools.ToolExceptionMapper;
import io.github.malonetalk.helper.session.SessionIdHelper;
import io.github.malonetalk.model.bo.AgentToolCallResultBo;
import io.github.malonetalk.model.bo.AgentToolDefinitionBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.ToolResultBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.service.metric.MetricClarificationService;
import io.github.malonetalk.service.permission.DataPermissionService;
import io.micrometer.tracing.Tracer;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/** 编排外部 Agent 的工具调用、会话上下文和追踪，复用工具调用器的权限检查。 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AgentToolServiceImpl implements AgentToolService {
    private static final String CLIENT_AGENT_CODE = "CLIENT";
    private static final String DEFAULT_SESSION = "__default__";
    private final AgentToolInvoker invoker;
    private final ToolExceptionMapper toolExceptions;
    private final MetricClarificationService metricClarification;
    private final DataPermissionService dataPermissions;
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
        // 参数绑定、工具查找和风险检查发生在工具方法之外，也必须沿用同一错误结果契约。
        ToolResultBo result =
                toolExceptions.runResult(
                        () -> {
                            ToolCallContext context = context(user, externalSessionId);
                            long startedAt = System.nanoTime();
                            try {
                                return invoker.invoke(name, input, context);
                            } finally {
                                log.info(
                                        "Agent tool call: tool={}, userId={}, sessionId={},"
                                                + " durationMs={}, traceId={}",
                                        name,
                                        user.userId(),
                                        context.sessionId(),
                                        (System.nanoTime() - startedAt) / 1_000_000,
                                        traceId.orElse(""));
                            }
                        });
        return new AgentToolCallResultBo(result, traceId);
    }

    @Override
    public boolean confirmMetricChoice(
            String metricKey, UserContextBo user, Optional<String> externalSessionId) {
        return metricClarification.confirmChoice(context(user, externalSessionId), metricKey);
    }

    /** 将外部会话归入 CLIENT 命名空间，并重新读取当前允许使用的数据源。 */
    private ToolCallContext context(UserContextBo user, Optional<String> externalSessionId) {
        String sessionId =
                SessionIdHelper.buildSessionId(
                        CLIENT_AGENT_CODE,
                        user.userId(),
                        externalSessionId.map(String::trim).orElse(DEFAULT_SESSION));
        return ToolCallContext.builder()
                .sessionId(sessionId)
                .userId(user.userId())
                .datasourceIds(
                        dataPermissions.accessibleDatasourceIds(user).stream().sorted().toList())
                .build();
    }
}
