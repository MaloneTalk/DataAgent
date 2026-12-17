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

import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.malonetalk.annotation.CliOperation;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.CliOperationDefinitionBo;
import io.github.malonetalk.model.vo.BaseVo;
import io.github.malonetalk.spi.cli.CliOperationPort;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Parameter;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.time.temporal.Temporal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.ApplicationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.ValueConstants;

/** 扫描带 {@link CliOperation} 的 Controller 方法，绑定 JSON 输入并通过 Spring 代理调用。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CliOperationRegistry implements CliOperationPort, SmartInitializingSingleton {
    private static final String UNSUPPORTED_TYPES_PACKAGE = "jakarta.servlet";
    private final ApplicationContext applicationContext;
    private final ObjectMapper objectMapper;
    private final Validator validator;
    private final DefaultParameterNameDiscoverer parameterNames =
            new DefaultParameterNameDiscoverer();

    private final Map<String, ExposedOperation> operations = new LinkedHashMap<>();

    @Override
    public void afterSingletonsInstantiated() {
        Map<String, Object> controllers =
                applicationContext.getBeansWithAnnotation(RestController.class);
        for (Object bean : controllers.values()) {
            Class<?> targetClass = AopUtils.getTargetClass(bean);
            for (Method method : targetClass.getDeclaredMethods()) {
                CliOperation annotation = method.getAnnotation(CliOperation.class);
                if (annotation != null) {
                    register(bean, targetClass, method, annotation);
                }
            }
        }
        if (operations.isEmpty()) {
            log.warn("No CLI maintenance operations registered.");
        } else {
            log.info(
                    "Registered {} CLI maintenance operations: {}",
                    operations.size(),
                    operations.keySet());
        }
    }

    @Override
    public List<CliOperationDefinitionBo> list() {
        return operations.values().stream().map(ExposedOperation::definition).toList();
    }

    @Override
    public CliOperationDefinitionBo describe(String name) {
        return requireOperation(name).definition();
    }

    @Override
    public BaseVo invoke(String name, Map<String, Object> input) {
        ExposedOperation operation = requireOperation(name);
        Map<String, Object> remaining = new LinkedHashMap<>();
        if (input != null) {
            remaining.putAll(input);
        }
        Object[] arguments = bindArguments(operation, remaining);
        validate(operation, arguments);
        try {
            // 必须调用 Spring 代理 Bean，确保 @RequirePermission 等 AOP 切面生效。
            Object result = operation.method().invoke(operation.bean(), arguments);
            if (result != null && !(result instanceof BaseVo)) {
                throw new IllegalStateException(
                        "CLI operation must return BaseVo: " + operation.name());
            }
            return (BaseVo) result;
        } catch (InvocationTargetException exception) {
            Throwable cause = exception.getCause();
            if (cause instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            if (cause instanceof Error error) {
                throw error;
            }
            throw BusinessErrorBuilder.forType(ErrorType.INTERNAL_ERROR)
                    .message("CLI operation execution failed.")
                    .cause(cause)
                    .toException();
        } catch (IllegalAccessException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private void register(
            Object bean, Class<?> targetClass, Method method, CliOperation annotation) {
        String name = annotation.name() == null ? "" : annotation.name().trim();
        if (name.isEmpty()) {
            throw new IllegalStateException("CLI operation name must not be blank: " + method);
        }
        if (annotation.description() == null || annotation.description().isBlank()) {
            throw new IllegalStateException("CLI operation description is required: " + name);
        }
        if (!Modifier.isPublic(method.getModifiers())) {
            throw new IllegalStateException("CLI operation method must be public: " + name);
        }
        if (!BaseVo.class.isAssignableFrom(method.getReturnType())) {
            throw new IllegalStateException("CLI operation method must return BaseVo: " + name);
        }
        if (operations.containsKey(name)) {
            throw new IllegalStateException("Duplicate CLI operation name: " + name);
        }
        String[] discoveredNames = parameterNames.getParameterNames(method);
        List<BoundParameter> bound = new ArrayList<>();
        BoundParameter body = null;
        for (int index = 0; index < method.getParameterCount(); index++) {
            Parameter parameter = method.getParameters()[index];
            if (isUnsupported(parameter.getType())) {
                throw new IllegalStateException(
                        "CLI operation does not support parameter type: " + name);
            }
            PathVariable pathVariable = parameter.getAnnotation(PathVariable.class);
            RequestParam requestParam = parameter.getAnnotation(RequestParam.class);
            if (pathVariable != null) {
                bound.add(
                        new BoundParameter(
                                BoundKind.PATH,
                                parameterName(pathVariable.value(), discoveredNames, index),
                                true,
                                null,
                                parameter,
                                index));
            } else if (requestParam != null) {
                String defaultValue =
                        ValueConstants.DEFAULT_NONE.equals(requestParam.defaultValue())
                                ? null
                                : requestParam.defaultValue();
                bound.add(
                        new BoundParameter(
                                BoundKind.QUERY,
                                parameterName(requestParam.value(), discoveredNames, index),
                                requestParam.required(),
                                defaultValue,
                                parameter,
                                index));
            } else {
                if (isSimpleType(parameter.getType())) {
                    throw new IllegalStateException(
                            "CLI operation supports simple path/query parameters or one DTO: "
                                    + name);
                }
                if (body != null) {
                    throw new IllegalStateException(
                            "CLI operation supports at most one request body DTO: " + name);
                }
                body = new BoundParameter(BoundKind.BODY, null, true, null, parameter, index);
                bound.add(body);
            }
        }
        operations.put(
                name,
                new ExposedOperation(
                        name,
                        annotation,
                        bean,
                        method,
                        List.copyOf(bound),
                        buildParameters(bound)));
    }

    private Object[] bindArguments(ExposedOperation operation, Map<String, Object> remaining) {
        Object[] arguments = new Object[operation.method().getParameterCount()];
        for (BoundParameter parameter : operation.parameters()) {
            if (parameter.kind() == BoundKind.BODY) {
                arguments[parameter.index()] = convertBody(operation.name(), parameter, remaining);
                continue;
            }
            arguments[parameter.index()] = bindPathOrQuery(operation.name(), parameter, remaining);
        }
        return arguments;
    }

    private Object bindPathOrQuery(
            String operationName, BoundParameter parameter, Map<String, Object> remaining) {
        Object raw = remaining.remove(parameter.name());
        if (raw == null) {
            if (parameter.defaultValue() != null) {
                raw = parameter.defaultValue();
            } else if (parameter.required()) {
                throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                        .message("Missing parameter: " + parameter.name())
                        .hint("Read the operation definition and provide: " + parameter.name())
                        .toException();
            } else {
                return null;
            }
        }
        try {
            return objectMapper.convertValue(raw, javaType(parameter.parameter()));
        } catch (IllegalArgumentException exception) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("Invalid value for parameter '" + parameter.name() + "'.")
                    .cause(exception)
                    .toException();
        }
    }

    private Object convertBody(
            String operationName, BoundParameter parameter, Map<String, Object> remaining) {
        try {
            return objectMapper.convertValue(remaining, javaType(parameter.parameter()));
        } catch (IllegalArgumentException exception) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("Invalid request body for operation: " + operationName)
                    .cause(exception)
                    .toException();
        }
    }

    private void validate(ExposedOperation operation, Object[] arguments) {
        Set<ConstraintViolation<?>> violations =
                new LinkedHashSet<>(
                        validator
                                .forExecutables()
                                .validateParameters(
                                        operation.bean(), operation.method(), arguments));
        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(violations);
        }
        for (BoundParameter parameter : operation.parameters()) {
            if (parameter.kind() != BoundKind.BODY) {
                continue;
            }
            Object value = arguments[parameter.index()];
            if (value != null) {
                violations.addAll(validator.validate(value));
            }
        }
        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(violations);
        }
    }

    private ExposedOperation requireOperation(String name) {
        return Optional.ofNullable(operations.get(name))
                .orElseThrow(
                        () ->
                                BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                                        .message("Operation not found: " + name)
                                        .hint(
                                                "Call GET /agent/maintenance/operations to list"
                                                        + " available operations.")
                                        .toException());
    }

    private Map<String, Object> buildParameters(List<BoundParameter> parameters) {
        Map<String, Object> properties = new LinkedHashMap<>();
        List<String> required = new ArrayList<>();
        Set<String> consumedNames = new LinkedHashSet<>();
        for (BoundParameter parameter : parameters) {
            if (parameter.name() != null) {
                consumedNames.add(parameter.name());
            }
        }
        for (BoundParameter parameter : parameters) {
            if (parameter.kind() == BoundKind.BODY) {
                addDtoProperties(
                        parameter.parameter().getType(), consumedNames, properties, required);
                continue;
            }
            properties.put(parameter.name(), simpleSchema(parameter.parameter().getType()));
            if (parameter.required()) {
                required.add(parameter.name());
            }
        }
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        if (!required.isEmpty()) {
            schema.put("required", required);
        }
        return schema;
    }

    private void addDtoProperties(
            Class<?> type,
            Set<String> consumedNames,
            Map<String, Object> properties,
            List<String> required) {
        Class<?> current = type;
        while (current != null && current != Object.class) {
            for (Field field : current.getDeclaredFields()) {
                if (field.isSynthetic()
                        || Modifier.isStatic(field.getModifiers())
                        || Modifier.isTransient(field.getModifiers())
                        || consumedNames.contains(field.getName())
                        || properties.containsKey(field.getName())) {
                    continue;
                }
                Map<String, Object> schema = simpleSchema(field.getGenericType());
                if (required(field)) {
                    required.add(field.getName());
                }
                properties.put(field.getName(), schema);
            }
            current = current.getSuperclass();
        }
    }

    private boolean required(Field field) {
        return field.isAnnotationPresent(NotNull.class)
                || field.isAnnotationPresent(NotBlank.class)
                || field.isAnnotationPresent(NotEmpty.class);
    }

    private Map<String, Object> simpleSchema(Type type) {
        Map<String, Object> schema = new LinkedHashMap<>();
        Class<?> raw = rawClass(type);
        if (raw == null) {
            schema.put("type", "object");
            return schema;
        }
        if (Collection.class.isAssignableFrom(raw)) {
            schema.put("type", "array");
            if (type instanceof ParameterizedType parameterized
                    && parameterized.getActualTypeArguments().length > 0) {
                schema.put("items", simpleSchema(parameterized.getActualTypeArguments()[0]));
            } else {
                schema.put("items", Map.of("type", "string"));
            }
            return schema;
        }
        if (Map.class.isAssignableFrom(raw)) {
            schema.put("type", "object");
            return schema;
        }
        if (raw.isEnum()) {
            schema.put("type", "string");
            schema.put(
                    "enum",
                    List.of(raw.getEnumConstants()).stream().map(Object::toString).toList());
            return schema;
        }
        schema.put("type", scalarType(raw));
        return schema;
    }

    private String scalarType(Class<?> type) {
        if (type == boolean.class || type == Boolean.class) {
            return "boolean";
        }
        if (Number.class.isAssignableFrom(type)
                || type == int.class
                || type == long.class
                || type == double.class
                || type == float.class
                || type == short.class
                || type == byte.class) {
            return type == BigDecimal.class
                            || type == Double.class
                            || type == double.class
                            || type == Float.class
                            || type == float.class
                    ? "number"
                    : "integer";
        }
        if (type == String.class
                || CharSequence.class.isAssignableFrom(type)
                || Temporal.class.isAssignableFrom(type)
                || type.isEnum()) {
            return "string";
        }
        return "object";
    }

    private Class<?> rawClass(Type type) {
        if (type instanceof Class<?> clazz) {
            return clazz;
        }
        if (type instanceof ParameterizedType parameterized
                && parameterized.getRawType() instanceof Class<?> clazz) {
            return clazz;
        }
        return null;
    }

    private JavaType javaType(Parameter parameter) {
        return objectMapper.getTypeFactory().constructType(parameter.getParameterizedType());
    }

    private boolean isUnsupported(Class<?> type) {
        return type.getName().startsWith(UNSUPPORTED_TYPES_PACKAGE)
                || org.springframework.core.io.Resource.class.isAssignableFrom(type)
                || java.io.OutputStream.class.isAssignableFrom(type)
                || java.io.InputStream.class.isAssignableFrom(type);
    }

    private boolean isSimpleType(Class<?> type) {
        return type.isPrimitive()
                || type.isEnum()
                || Number.class.isAssignableFrom(type)
                || type == String.class
                || type == Boolean.class
                || type == Character.class
                || Temporal.class.isAssignableFrom(type);
    }

    private String parameterName(String declared, String[] discoveredNames, int index) {
        if (StringUtils.hasText(declared)) {
            return declared;
        }
        if (discoveredNames != null
                && index < discoveredNames.length
                && StringUtils.hasText(discoveredNames[index])) {
            return discoveredNames[index];
        }
        throw new IllegalStateException("Cannot determine CLI parameter name at index " + index);
    }

    private enum BoundKind {
        PATH,
        QUERY,
        BODY
    }

    private record BoundParameter(
            BoundKind kind,
            String name,
            boolean required,
            String defaultValue,
            Parameter parameter,
            int index) {}

    private record ExposedOperation(
            String name,
            CliOperation annotation,
            Object bean,
            Method method,
            List<BoundParameter> parameters,
            Map<String, Object> definitionParameters) {
        CliOperationDefinitionBo definition() {
            return new CliOperationDefinitionBo(
                    name, annotation.description(), annotation.readOnly(), definitionParameters);
        }
    }
}
