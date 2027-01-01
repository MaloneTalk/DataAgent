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
package io.github.malonetalk.agent.tools;

import io.agentscope.core.memory.Memory;
import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolExecutionContext;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.helper.tool.ToolInvocationHelper;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.ToolResultBo;
import io.github.malonetalk.spi.DataAgentTool;
import jakarta.annotation.PostConstruct;
import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.aop.support.AopUtils;
import org.springframework.stereotype.Component;

/** 通过同一 Spring 代理调用 SDK 已注册工具，供二次验证后的原工具恢复使用。 */
@Component
@RequiredArgsConstructor
public class AgentToolRuntime {

    private final List<DataAgentTool> tools;
    private final ToolInvocationHelper invocationHelper;
    private final Map<String, RegisteredTool> registry = new LinkedHashMap<>();

    @PostConstruct
    void init() {
        for (DataAgentTool bean : tools) {
            for (Method method : AopUtils.getTargetClass(bean).getDeclaredMethods()) {
                Tool annotation = method.getAnnotation(Tool.class);
                if (annotation == null) {
                    continue;
                }
                method.setAccessible(true);
                String name = annotation.name().isBlank() ? method.getName() : annotation.name();
                if (registry.containsKey(name)) {
                    throw new IllegalStateException("Duplicate SDK tool name: " + name);
                }
                registry.put(
                        name,
                        new RegisteredTool(bean, method, invocationHelper.bindParameters(method)));
            }
        }
    }

    /** 按工具名和原始输入调用 Spring 代理方法；权限和二次验证由代理切面重新校验。 */
    public ToolResultBo invoke(
            String name, Map<String, Object> input, ToolCallContext context, Memory memory) {
        RegisteredTool tool = registry.get(name);
        if (tool == null) {
            throw BusinessErrorBuilder.forType(ErrorType.TOOL_NOT_FOUND).format(name).toException();
        }
        ToolExecutionContext.Builder executionContext =
                ToolExecutionContext.builder().register(context);
        if (memory != null) {
            executionContext.register(Memory.class, memory);
        }
        Object[] arguments =
                invocationHelper.arguments(
                        name, tool.parameters(), input, executionContext.build());
        return invocationHelper.invoke(tool.bean(), tool.method(), arguments);
    }

    private record RegisteredTool(
            DataAgentTool bean,
            Method method,
            List<ToolInvocationHelper.BoundParameter> parameters) {}
}
