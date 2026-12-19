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

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.cfg.CoercionAction;
import com.fasterxml.jackson.databind.cfg.CoercionInputShape;
import com.fasterxml.jackson.databind.type.LogicalType;
import io.agentscope.core.memory.Memory;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.tool.AgentTool;
import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolCallParam;
import io.agentscope.core.tool.ToolExecutionContext;
import io.agentscope.core.tool.ToolParam;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.core.util.JsonSchemaUtils;
import io.github.malonetalk.common.ToolCallConstants;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.AgentToolDefinitionBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.ToolResultBo;
import io.github.malonetalk.service.tool.ToolRiskService;
import io.github.malonetalk.utils.LogValueUtils;
import jakarta.annotation.PostConstruct;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/** 共用工具参数绑定与元信息；REST 和 SDK 均调用 Spring 工具代理，保留权限切面。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AgentToolInvoker {

    private final List<DataAgentTool> tools;
    private final ObjectMapper objectMapper;
    private ObjectMapper metricMapper;
    private final ToolRiskService toolRiskService;
    private final Map<String, ExposedTool> exposed = new LinkedHashMap<>();
    private volatile List<AgentToolDefinitionBo> definitions = List.of();

    @PostConstruct
    void init() {
        // 仅指标查询严格区分 JSON 类型，避免枚举序号、截断小数或字符串转换改变统计口径。
        metricMapper =
                objectMapper
                        .copy()
                        .enable(DeserializationFeature.FAIL_ON_NUMBERS_FOR_ENUMS)
                        .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT);
        metricMapper
                .coercionConfigFor(LogicalType.Integer)
                .setCoercion(CoercionInputShape.String, CoercionAction.Fail)
                .setCoercion(CoercionInputShape.EmptyString, CoercionAction.Fail);
        metricMapper
                .coercionConfigFor(LogicalType.Textual)
                .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
                .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail);
        for (DataAgentTool bean : tools) {
            bean.restToolMethods().forEach(method -> register(bean, method));
        }
        // 工具 Bean 只会在启动时注册一次，列表定义无需每次请求重新生成。
        definitions = exposed.values().stream().map(this::definition).toList();
        log.info("Registered {} REST agent tools: {}", exposed.size(), exposed.keySet());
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
                arguments(tool, input, ToolExecutionContext.builder().register(context).build());
        toolRiskService.requireAllowed(context, name, input == null ? Map.of() : input);
        return invoke(tool, arguments);
    }

    /** 参数来自模型输入或受信任的执行上下文；上下文身份及记忆不暴露给模型填写。 */
    private Object[] arguments(
            ExposedTool tool, Map<String, Object> input, ToolExecutionContext context) {
        // 指标查询漏掉筛选或时间范围会改变统计口径。仅对该工具严格匹配公开参数，保持其他工具兼容。
        boolean metricQuery = ToolCallConstants.QUERY_METRICS.equals(tool.name());
        if (metricQuery && input != null) {
            for (String key : input.keySet()) {
                if (key == null
                        || tool.parameters().stream().noneMatch(p -> key.equals(p.name()))) {
                    throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                            .message("未知的指标查询参数：" + LogValueUtils.identifier(key))
                            .hint("请按 query_metrics 的参数定义检查字段名。")
                            .toException();
                }
            }
        }
        Object[] arguments = new Object[tool.method().getParameterCount()];
        for (BoundParameter parameter : tool.parameters()) {
            if (parameter.name() == null) {
                arguments[parameter.index()] =
                        context == null ? null : context.get((Class<?>) parameter.type());
                continue;
            }
            Object value = input == null ? null : input.get(parameter.name());
            if (value == null) {
                if (parameter.required()) {
                    throw BusinessErrorBuilder.forType(ErrorType.TOOL_PARAMETER_MISSING)
                            .format(parameter.name())
                            .toException();
                }
                arguments[parameter.index()] = null;
                continue;
            }
            arguments[parameter.index()] =
                    convertParameterValue(
                            parameter, value, metricQuery ? metricMapper : objectMapper);
        }

        return arguments;
    }

    /** Method 来自用户类，接收者始终为 Spring Bean 代理，不能解包到原始对象。 */
    private ToolResultBo invoke(ExposedTool tool, Object[] arguments) {
        try {
            Object result = tool.method().invoke(tool.bean(), arguments);
            if (result instanceof ToolResultBo toolResult) {
                return toolResult;
            }
            throw new IllegalStateException(
                    "Tool method must return ToolResultBo: " + tool.method());
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            throw new IllegalStateException(cause);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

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
                var tool = new ExposedTool(bean, method, annotation, "", bindParameters(method));
                if (!names.add(tool.name())) {
                    throw new IllegalStateException("Duplicate SDK tool name: " + tool.name());
                }
                toolkit.registerAgentTool(sdkTool(tool, exceptions));
            }
        }
    }

    /** 只适配 SDK 的元信息与返回类型；实际执行和参数绑定继续复用同一个代理调用入口。 */
    private AgentTool sdkTool(ExposedTool tool, ToolExceptionMapper exceptions) {
        var definition = definition(tool, tool.tool().description());
        var converter = BeanUtils.instantiateClass(tool.tool().converter());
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
                                                tool.name(),
                                                Optional.ofNullable(param.getContext())
                                                        .map(
                                                                context ->
                                                                        context.get(
                                                                                ToolCallContext
                                                                                        .class)),
                                                () ->
                                                        invoke(
                                                                tool,
                                                                arguments(
                                                                        tool,
                                                                        param.getInput(),
                                                                        param.getContext()))))
                        .map(
                                result ->
                                        converter.convert(
                                                result, tool.method().getGenericReturnType()));
            }
        };
    }

    /** 参数转换失败只反馈字段名和修正方式，原始输入及 Jackson 内部错误保留在 cause 中。 */
    private Object convertParameterValue(
            BoundParameter parameter, Object value, ObjectMapper mapper) {
        JavaType javaType = mapper.getTypeFactory().constructType(parameter.type());
        try {
            return mapper.convertValue(value, javaType);
        } catch (IllegalArgumentException exception) {
            throw BusinessErrorBuilder.forType(ErrorType.TOOL_PARAMETER_INVALID)
                    .format(parameter.name())
                    .cause(exception)
                    .toException();
        }
    }

    private void register(DataAgentTool bean, Method method) {
        Tool tool = method.getAnnotation(Tool.class);
        if (tool == null) {
            throw new IllegalStateException("@RestTool method must also have @Tool: " + method);
        }
        method.setAccessible(true);
        RestTool restTool = method.getAnnotation(RestTool.class);
        String name = tool.name().isBlank() ? method.getName() : tool.name();
        ExposedTool existing =
                exposed.putIfAbsent(
                        name,
                        new ExposedTool(
                                bean,
                                method,
                                tool,
                                restTool == null ? "" : restTool.description(),
                                bindParameters(method)));
        if (existing != null) {
            throw new IllegalStateException("Duplicate REST tool name: " + name);
        }
    }

    private List<BoundParameter> bindParameters(Method method) {
        Parameter[] parameters = method.getParameters();
        List<BoundParameter> bound = new ArrayList<>(parameters.length);
        for (int index = 0; index < parameters.length; index++) {
            Parameter parameter = parameters[index];
            if (parameter.getType() == ToolCallContext.class
                    || parameter.getType() == Memory.class) {
                bound.add(new BoundParameter(null, false, parameter.getType(), index, null));
                continue;
            }
            ToolParam toolParam = parameter.getAnnotation(ToolParam.class);
            if (toolParam == null) {
                throw new IllegalStateException(
                        "Tool parameter must be annotated with @ToolParam: " + parameter);
            }
            bound.add(
                    new BoundParameter(
                            toolParam.name(),
                            toolParam.required(),
                            parameter.getParameterizedType(),
                            index,
                            toolParam.description()));
        }
        return bound;
    }

    private AgentToolDefinitionBo definition(ExposedTool tool) {
        String description =
                tool.restDescription().isBlank()
                        ? tool.tool().description()
                        : tool.restDescription();
        return definition(tool, description);
    }

    private AgentToolDefinitionBo definition(ExposedTool tool, String annotatedDescription) {
        Map<String, Object> properties = new LinkedHashMap<>();
        List<String> required = new ArrayList<>();
        Map<String, Object> definitions = new LinkedHashMap<>();
        for (BoundParameter parameter : tool.parameters()) {
            if (parameter.name() == null) {
                continue;
            }
            Map<String, Object> schema = JsonSchemaUtils.generateSchemaFromType(parameter.type());
            if (parameter.description() != null && !parameter.description().isBlank()) {
                schema.put("description", parameter.description());
            }
            // 嵌套模型的 $ref 从根文档解析，按 SDK 规则提升每个参数的定义。
            for (String key : List.of("$defs", "definitions")) {
                if (schema.remove(key) instanceof Map<?, ?> nested) {
                    nested.forEach((name, value) -> definitions.put((String) name, value));
                }
            }
            properties.put(parameter.name(), schema);
            if (parameter.required()) {
                required.add(parameter.name());
            }
        }

        Map<String, Object> parameters = new LinkedHashMap<>();
        parameters.put("type", "object");
        parameters.put("properties", properties);
        if (ToolCallConstants.QUERY_METRICS.equals(tool.name()))
            parameters.put("additionalProperties", false);
        if (!definitions.isEmpty()) {
            parameters.put("$defs", definitions);
        }
        if (!required.isEmpty()) {
            parameters.put("required", required);
        }

        String description =
                annotatedDescription.isBlank() ? "Tool: " + tool.name() : annotatedDescription;
        return new AgentToolDefinitionBo(tool.name(), description, parameters);
    }

    private record BoundParameter(
            String name, boolean required, Type type, int index, String description) {}

    private record ExposedTool(
            DataAgentTool bean,
            Method method,
            Tool tool,
            String restDescription,
            List<BoundParameter> parameters) {
        String name() {
            return tool.name().isBlank() ? method.getName() : tool.name();
        }
    }
}
