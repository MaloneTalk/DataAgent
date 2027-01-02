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
package io.github.malonetalk.helper.tool;

import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.memory.Memory;
import io.agentscope.core.tool.ToolCallParam;
import io.agentscope.core.tool.ToolExecutionContext;
import io.agentscope.core.tool.ToolParam;
import io.agentscope.core.util.JsonSchemaUtils;
import io.github.malonetalk.common.ToolCallConstants;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.AgentToolDefinitionBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.ToolResultBo;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 共享 Agent 工具的方法参数绑定、schema 生成和 Spring 代理调用逻辑。 */
@Component
@RequiredArgsConstructor
public class ToolInvocationHelper {

    private final ObjectMapper objectMapper;

    /** 解析方法参数，区分模型输入的 @ToolParam 与运行时注入上下文。 */
    public List<BoundParameter> bindParameters(Method method) {
        Parameter[] parameters = method.getParameters();
        List<BoundParameter> bound = new ArrayList<>(parameters.length);
        for (int index = 0; index < parameters.length; index++) {
            Parameter parameter = parameters[index];
            if (parameter.getType() == ToolCallContext.class
                    || parameter.getType() == Memory.class) {
                bound.add(new BoundParameter(null, false, parameter.getType(), index, null, false));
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
                            toolParam.description(),
                            parameter.isAnnotationPresent(Deprecated.class)));
        }
        return bound;
    }

    /** SDK 可能已将过滤小数转换成浮点数，指标查询先从原文恢复，再与 REST 共用参数校验。 */
    public Object[] arguments(String name, List<BoundParameter> parameters, ToolCallParam param) {
        var input =
                ToolCallConstants.QUERY_METRICS.equals(name)
                        ? MetricToolInput.sdkInput(param)
                        : param.getInput();
        return arguments(name, parameters, input, param.getContext());
    }

    /** 按绑定定义转换模型输入并注入运行时上下文。 */
    public Object[] arguments(
            String name,
            List<BoundParameter> parameters,
            Map<String, Object> input,
            ToolExecutionContext context) {
        ObjectMapper mapper = objectMapper;
        if (ToolCallConstants.QUERY_METRICS.equals(name)) {
            MetricToolInput.validateFields(parameters, input);
            mapper = MetricToolInput.MAPPER;
        }
        Object[] arguments = new Object[parameters.size()];
        for (BoundParameter parameter : parameters) {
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
            arguments[parameter.index()] = convertParameterValue(mapper, parameter, value);
        }
        return arguments;
    }

    /** 通过 Spring 代理调用工具方法，方法返回必须为 ToolResultBo。 */
    public ToolResultBo invoke(Object bean, Method method, Object[] arguments) {
        try {
            Object result = method.invoke(bean, arguments);
            if (result instanceof ToolResultBo toolResult) {
                return toolResult;
            }
            throw new IllegalStateException("Tool method must return ToolResultBo: " + method);
        } catch (InvocationTargetException exception) {
            Throwable cause = exception.getCause();
            if (cause instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            throw new IllegalStateException(cause);
        } catch (IllegalAccessException exception) {
            throw new IllegalStateException(exception);
        }
    }

    /** 根据参数定义生成工具元信息。 */
    public AgentToolDefinitionBo definition(
            String name, String description, List<BoundParameter> parameters) {
        Map<String, Object> properties = new LinkedHashMap<>();
        List<String> required = new ArrayList<>();
        Map<String, Object> definitions = new LinkedHashMap<>();
        for (BoundParameter parameter : parameters) {
            // 已废弃的可选参数仍可绑定旧请求，但不再向模型和工具目录推荐。
            if (parameter.name() == null || parameter.deprecated() && !parameter.required()) {
                continue;
            }
            Map<String, Object> schema = JsonSchemaUtils.generateSchemaFromType(parameter.type());
            if (parameter.description() != null && !parameter.description().isBlank()) {
                schema.put("description", parameter.description());
            }
            // 嵌套模型的 $ref 从根文档解析，按 SDK 规则提升每个参数的定义。
            for (String key : List.of("$defs", "definitions")) {
                if (schema.remove(key) instanceof Map<?, ?> nested) {
                    nested.forEach((keyName, value) -> definitions.put((String) keyName, value));
                }
            }
            properties.put(parameter.name(), schema);
            if (parameter.required()) {
                required.add(parameter.name());
            }
        }

        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        if (ToolCallConstants.QUERY_METRICS.equals(name)) schema.put("additionalProperties", false);
        if (!definitions.isEmpty()) {
            schema.put("$defs", definitions);
        }
        if (!required.isEmpty()) {
            schema.put("required", required);
        }
        String resolvedDescription = description.isBlank() ? "Tool: " + name : description;
        return new AgentToolDefinitionBo(name, resolvedDescription, schema);
    }

    /** 参数转换失败只反馈字段名和修正方式，原始输入及 Jackson 内部错误保留在 cause 中。 */
    private Object convertParameterValue(
            ObjectMapper mapper, BoundParameter parameter, Object value) {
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

    /** 工具方法中模型可填写参数的绑定定义。 */
    public record BoundParameter(
            String name,
            boolean required,
            Type type,
            int index,
            String description,
            boolean deprecated) {}
}
