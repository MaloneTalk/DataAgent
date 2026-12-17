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
package io.github.malonetalk.infrastructure.cli;

import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolExecutionContext;
import io.github.malonetalk.annotation.CliTool;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.helper.tool.ToolInvocationHelper;
import io.github.malonetalk.helper.tool.ToolInvocationHelper.BoundParameter;
import io.github.malonetalk.model.bo.AgentToolDefinitionBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.ToolResultBo;
import io.github.malonetalk.spi.DataAgentTool;
import io.github.malonetalk.spi.cli.ToolRiskPort;
import jakarta.annotation.PostConstruct;
import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** 注册并通过 Spring 代理调用暴露给外部 CLI 的 @CliTool 工具方法。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AgentToolInvoker {

    private final List<DataAgentTool> tools;
    private final ToolInvocationHelper invocationHelper;
    private final ToolRiskPort toolRiskService;
    private final Map<String, ExposedTool> exposed = new LinkedHashMap<>();
    private volatile List<AgentToolDefinitionBo> definitions = List.of();

    @PostConstruct
    void init() {
        for (DataAgentTool bean : tools) {
            bean.cliToolMethods().forEach(method -> register(bean, method));
        }
        // 工具 Bean 只会在启动时注册一次，列表定义无需每次请求重新生成。
        definitions = exposed.values().stream().map(ExposedTool::definition).toList();
        log.info("Registered {} CLI agent tools: {}", exposed.size(), exposed.keySet());
    }

    public List<AgentToolDefinitionBo> list() {
        return definitions;
    }

    public ToolResultBo invoke(String name, Map<String, Object> input, ToolCallContext context) {
        ExposedTool tool =
                Optional.ofNullable(exposed.get(name))
                        .orElseThrow(
                                () ->
                                        BusinessErrorBuilder.forType(ErrorType.TOOL_NOT_FOUND)
                                                .format(name)
                                                .toException());
        Object[] arguments =
                invocationHelper.arguments(
                        tool.parameters(),
                        input,
                        ToolExecutionContext.builder().register(context).build());
        toolRiskService.requireAllowed(context, name, input == null ? Map.of() : input);
        return invocationHelper.invoke(tool.bean(), tool.method(), arguments);
    }

    private void register(DataAgentTool bean, Method method) {
        Tool tool = method.getAnnotation(Tool.class);
        if (tool == null) {
            throw new IllegalStateException("@CliTool method must also have @Tool: " + method);
        }
        method.setAccessible(true);
        CliTool cliTool = method.getAnnotation(CliTool.class);
        String name = tool.name().isBlank() ? method.getName() : tool.name();
        String description =
                cliTool == null || cliTool.description().isBlank()
                        ? tool.description()
                        : cliTool.description();
        List<BoundParameter> parameters = invocationHelper.bindParameters(method);
        ExposedTool existing =
                exposed.putIfAbsent(
                        name,
                        new ExposedTool(
                                bean,
                                method,
                                parameters,
                                invocationHelper.definition(name, description, parameters)));
        if (existing != null) {
            throw new IllegalStateException("Duplicate CLI tool name: " + name);
        }
    }

    private record ExposedTool(
            DataAgentTool bean,
            Method method,
            List<BoundParameter> parameters,
            AgentToolDefinitionBo definition) {}
}
