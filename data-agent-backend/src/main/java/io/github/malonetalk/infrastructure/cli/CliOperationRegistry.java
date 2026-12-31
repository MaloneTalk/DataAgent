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
package io.github.malonetalk.infrastructure.cli;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.module.jsonSchema.JsonSchema;
import com.fasterxml.jackson.module.jsonSchema.JsonSchemaGenerator;
import io.github.malonetalk.annotation.CliOperation;
import io.github.malonetalk.annotation.CliOperationParam;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.CliOperationDefinitionBo;
import io.github.malonetalk.model.vo.BaseVo;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Parameter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.ApplicationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.MethodIntrospector;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** 扫描带 {@link CliOperation} 的 Controller 方法，绑定 JSON 输入并通过 Spring 代理调用。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CliOperationRegistry implements SmartInitializingSingleton {
    private static final TypeReference<Map<String, Object>> SCHEMA_MAP_TYPE =
            new TypeReference<>() {};

    private final ApplicationContext applicationContext;
    private final ObjectMapper objectMapper;
    private final Validator validator;
    private final DefaultParameterNameDiscoverer parameterNames =
            new DefaultParameterNameDiscoverer();
    private final Map<String, ExposedOperation> operations = new LinkedHashMap<>();
    private JsonSchemaGenerator schemaGenerator;

    @Override
    public void afterSingletonsInstantiated() {
        this.schemaGenerator = new JsonSchemaGenerator(objectMapper);
        Map<String, Object> controllers =
                applicationContext.getBeansWithAnnotation(RestController.class);
        for (Object bean : controllers.values()) {
            Class<?> targetClass = AopUtils.getTargetClass(bean);
            Map<Method, CliOperation> methods =
                    MethodIntrospector.selectMethods(
                            targetClass,
                            (MethodIntrospector.MetadataLookup<CliOperation>)
                                    method ->
                                            AnnotatedElementUtils.findMergedAnnotation(
                                                    method, CliOperation.class));
            methods.forEach(
                    (method, annotation) -> register(bean, targetClass, method, annotation));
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

    public List<CliOperationDefinitionBo> list() {
        return operations.values().stream().map(ExposedOperation::definition).toList();
    }

    public CliOperationDefinitionBo describe(String name) {
        return requireOperation(name).definition();
    }

    public BaseVo invoke(String name, Map<String, Object> input) {
        ExposedOperation operation = requireOperation(name);
        Map<String, Object> remaining = new LinkedHashMap<>();
        if (input != null) {
            remaining.putAll(input);
        }
        Object[] arguments = bindArguments(operation, remaining);
        var violations =
                validator
                        .forExecutables()
                        .validateParameters(operation.bean(), operation.method(), arguments);
        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(violations);
        }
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
        if (!Modifier.isPublic(targetClass.getModifiers())) {
            throw new IllegalStateException("CLI operation controller must be public: " + name);
        }
        if (!Modifier.isPublic(method.getModifiers())) {
            throw new IllegalStateException("CLI operation method must be public: " + name);
        }
        if (!BaseVo.class.isAssignableFrom(method.getReturnType())) {
            throw new IllegalStateException("CLI operation must return BaseVo: " + name);
        }
        if (operations.containsKey(name)) {
            throw new IllegalStateException("Duplicate CLI operation name: " + name);
        }
        String[] discoveredNames = parameterNames.getParameterNames(method);
        List<PathParameter> pathParameters = new ArrayList<>();
        DtoParameter dto = null;
        for (int index = 0; index < method.getParameterCount(); index++) {
            Parameter parameter = method.getParameters()[index];
            PathVariable pathVariable = parameter.getAnnotation(PathVariable.class);
            if (pathVariable != null) {
                pathParameters.add(
                        new PathParameter(
                                parameterName(pathVariable.value(), discoveredNames, index),
                                parameter,
                                index));
                continue;
            }
            if (!parameter.isAnnotationPresent(CliOperationParam.class)) {
                throw new IllegalStateException(
                        "CLI operation parameters must be @PathVariable or @CliOperationParam: "
                                + name);
            }
            if (dto != null) {
                throw new IllegalStateException(
                        "CLI operation supports at most one DTO parameter: " + name);
            }
            dto = new DtoParameter(parameter, index);
        }
        if (dto != null) {
            Map<?, ?> dtoFields = dtoProperties(dto.parameter().getType());
            for (PathParameter path : pathParameters) {
                if (dtoFields.containsKey(path.name())) {
                    throw new IllegalStateException(
                            "CLI operation path parameter conflicts with DTO field: "
                                    + name
                                    + "."
                                    + path.name());
                }
            }
        }
        operations.put(
                name,
                new ExposedOperation(
                        name,
                        annotation,
                        bean,
                        method,
                        List.copyOf(pathParameters),
                        dto,
                        buildParameters(pathParameters, dto)));
    }

    private Object[] bindArguments(ExposedOperation operation, Map<String, Object> remaining) {
        Object[] arguments = new Object[operation.method().getParameterCount()];
        for (PathParameter path : operation.pathParameters()) {
            Object raw = remaining.remove(path.name());
            if (raw == null) {
                throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                        .message("Missing parameter: " + path.name())
                        .hint("Read the operation definition and provide: " + path.name())
                        .toException();
            }
            arguments[path.index()] =
                    convert(raw, path.parameter(), "parameter '" + path.name() + "'");
        }
        if (operation.dto() != null) {
            arguments[operation.dto().index()] =
                    convert(
                            remaining,
                            operation.dto().parameter(),
                            "request body for operation: " + operation.name());
        }
        return arguments;
    }

    private Object convert(Object raw, Parameter parameter, String label) {
        try {
            return objectMapper.convertValue(raw, javaType(parameter));
        } catch (IllegalArgumentException exception) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("Invalid " + label + ".")
                    .cause(exception)
                    .toException();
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

    private Map<String, Object> buildParameters(
            List<PathParameter> pathParameters, DtoParameter dto) {
        Map<String, Object> properties = new LinkedHashMap<>();
        List<String> required = new ArrayList<>();
        for (PathParameter path : pathParameters) {
            properties.put(path.name(), schemaFor(javaType(path.parameter())));
            required.add(path.name());
        }
        if (dto != null) {
            addDtoProperties(dto.parameter().getType(), properties, required);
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
            Class<?> type, Map<String, Object> properties, List<String> required) {
        Map<?, ?> bodyProperties = dtoProperties(type);
        for (Map.Entry<?, ?> entry : bodyProperties.entrySet()) {
            String name = String.valueOf(entry.getKey());
            properties.put(name, entry.getValue());
            if (!validator.validateValue(type, name, null).isEmpty()) {
                required.add(name);
            }
        }
    }

    private Map<?, ?> dtoProperties(Class<?> type) {
        JavaType javaType = objectMapper.getTypeFactory().constructType(type);
        Map<String, Object> bodySchema = schemaFor(javaType);
        return bodySchema.get("properties") instanceof Map<?, ?> map ? map : Map.of();
    }

    private Map<String, Object> schemaFor(JavaType type) {
        try {
            if (schemaGenerator == null) {
                schemaGenerator = new JsonSchemaGenerator(objectMapper);
            }
            JsonSchema schema = schemaGenerator.generateSchema(type);
            return objectMapper.convertValue(schema, SCHEMA_MAP_TYPE);
        } catch (JsonMappingException exception) {
            throw new IllegalStateException("Failed to generate JSON schema: " + type, exception);
        }
    }

    private JavaType javaType(Parameter parameter) {
        return objectMapper.getTypeFactory().constructType(parameter.getParameterizedType());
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

    private record PathParameter(String name, Parameter parameter, int index) {}

    private record DtoParameter(Parameter parameter, int index) {}

    private record ExposedOperation(
            String name,
            CliOperation annotation,
            Object bean,
            Method method,
            List<PathParameter> pathParameters,
            DtoParameter dto,
            Map<String, Object> definitionParameters) {
        CliOperationDefinitionBo definition() {
            return new CliOperationDefinitionBo(
                    name,
                    annotation.description(),
                    annotation.readOnly(),
                    Arrays.asList(annotation.constraints()),
                    definitionParameters);
        }
    }
}
