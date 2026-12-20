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
package io.github.malonetalk.agent.tools;

import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.tool.AgentTool;
import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolCallParam;
import io.agentscope.core.tool.Toolkit;
import io.github.malonetalk.helper.tool.ToolArgumentBinding;
import io.github.malonetalk.helper.tool.ToolExceptionMapper;
import io.github.malonetalk.helper.tool.ToolInvocationHelper;
import io.github.malonetalk.model.bo.AgentToolDefinitionBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.spi.DataAgentTool;
import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/** 将 Spring 工具 Bean 注册到内置 Agent 使用的 AgentScope Toolkit。 */
@Component
@RequiredArgsConstructor
public class AgentSdkToolkitRegistrar {

    private final List<DataAgentTool> tools;
    private final ToolInvocationHelper invocationHelper;

    /**
     * 使用 SDK 的 AgentTool 扩展注册 Spring 工具；SDK 默认只扫描运行时类声明的方法，
     * 无法读取 CGLIB 覆盖方法上原类的 @Tool 注解，因此在此显式关联原方法和代理 Bean。
     */
    public void registerSdkTools(Toolkit toolkit, ToolExceptionMapper exceptions) {
        Set<String> names = new HashSet<>();
        for (DataAgentTool bean : tools) {
            for (Method method : AopUtils.getTargetClass(bean).getDeclaredMethods()) {
                Tool annotation = method.getAnnotation(Tool.class);
                if (annotation == null) {
                    continue;
                }
                method.setAccessible(true);
                String name = annotation.name().isBlank() ? method.getName() : annotation.name();
                if (!names.add(name)) {
                    throw new IllegalStateException("Duplicate SDK tool name: " + name);
                }
                var binding = invocationHelper.bindParameters(name, method);
                var definition =
                        invocationHelper.definition(name, annotation.description(), binding);
                toolkit.registerAgentTool(
                        sdkTool(bean, method, annotation, binding, definition, exceptions));
            }
        }
    }

    private AgentTool sdkTool(
            DataAgentTool bean,
            Method method,
            Tool annotation,
            ToolArgumentBinding binding,
            AgentToolDefinitionBo definition,
            ToolExceptionMapper exceptions) {
        var converter = BeanUtils.instantiateClass(annotation.converter());
        return new AgentTool() {
            @Override
            public String getName() {
                return definition.name();
            }

            @Override
            public String getDescription() {
                return definition.description();
            }

            @Override
            public Map<String, Object> getParameters() {
                return definition.parameters();
            }

            @Override
            public Mono<ToolResultBlock> callAsync(ToolCallParam param) {
                // 调度和挂起恢复仍由 SDK ToolExecutor 负责。
                return Mono.fromCallable(
                                () ->
                                        exceptions.runOperation(
                                                definition.name(),
                                                Optional.ofNullable(param.getContext())
                                                        .map(
                                                                context ->
                                                                        context.get(
                                                                                ToolCallContext
                                                                                        .class)),
                                                () ->
                                                        invocationHelper.invoke(
                                                                bean,
                                                                method,
                                                                invocationHelper.arguments(
                                                                        binding,
                                                                        binding.sdkInput(param),
                                                                        param.getContext()))))
                        .map(result -> converter.convert(result, method.getGenericReturnType()));
            }
        };
    }
}
