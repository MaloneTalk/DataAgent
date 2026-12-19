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

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.cfg.CoercionAction;
import com.fasterxml.jackson.databind.cfg.CoercionInputShape;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.type.LogicalType;
import io.agentscope.core.tool.ToolCallParam;
import io.github.malonetalk.common.ToolCallConstants;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.utils.LogValueUtils;
import java.lang.reflect.Type;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** 注册时确定参数策略，REST 和 SDK 共用相同的字段校验、类型转换和 Schema 约束。 */
public final class ToolArgumentBinding {
    private final ObjectMapper mapper;
    private final Optional<Set<String>> allowed;

    ToolArgumentBinding(String name, ObjectMapper defaults, Stream<String> parameters) {
        boolean strict = ToolCallConstants.QUERY_METRICS.equals(name);
        mapper = strict ? METRIC_MAPPER : defaults;
        allowed =
                strict
                        ? Optional.of(
                                parameters
                                        .filter(Objects::nonNull)
                                        .collect(Collectors.toUnmodifiableSet()))
                        : Optional.empty();
    }

    private static final ObjectMapper METRIC_MAPPER =
            JsonMapper.builder()
                    .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
                    .enable(DeserializationFeature.FAIL_ON_NUMBERS_FOR_ENUMS)
                    .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
                    .withCoercionConfig(
                            LogicalType.Integer,
                            config ->
                                    config.setCoercion(
                                                    CoercionInputShape.String, CoercionAction.Fail)
                                            .setCoercion(
                                                    CoercionInputShape.EmptyString,
                                                    CoercionAction.Fail))
                    .withCoercionConfig(
                            LogicalType.Textual,
                            config ->
                                    config.setCoercion(
                                                    CoercionInputShape.Integer, CoercionAction.Fail)
                                            .setCoercion(
                                                    CoercionInputShape.Float, CoercionAction.Fail)
                                            .setCoercion(
                                                    CoercionInputShape.Boolean,
                                                    CoercionAction.Fail))
                    .build();

    /** 从原文解析小数。禁止把已舍入的 Double 再转成看似精确的 BigDecimal。 */
    public static Map<String, Object> parseMetricInput(String json) {
        if (json == null || json.isBlank()) return Map.of();
        try {
            Map<String, Object> input =
                    METRIC_MAPPER
                            .readerForMapOf(Object.class)
                            .with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
                            .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                            .readValue(json);
            return Optional.ofNullable(input).orElseGet(Map::of);
        } catch (JsonProcessingException exception) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("指标查询参数必须是 JSON 对象，同一层级不能出现重复字段")
                    .cause(exception)
                    .toException();
        }
    }

    Map<String, Object> sdkInput(ToolCallParam param) {
        var input = param.getInput();
        var block = param.getToolUseBlock();
        if (allowed.isEmpty() || block == null) return input;
        // 原始输入在 SDK 绑定为 Map 之前可能包含重复字段，包括没有 filters 的请求。
        var raw = parseMetricInput(block.getContent());
        if (input == null
                || !raw.containsKey("filters")
                || !input.containsKey("filters")
                || block.getInput() == null
                || !Objects.equals(input.get("filters"), block.getInput().get("filters")))
            return input;
        // 只还原 SDK 从原文解析的过滤条件，不覆盖执行器合并或改写过的参数。
        var restored = new HashMap<>(input);
        restored.put("filters", raw.get("filters"));
        return restored;
    }

    void applySchema(Map<String, Object> schema) {
        if (allowed.isPresent()) schema.put("additionalProperties", false);
    }

    void validateFields(Map<String, Object> input) {
        if (input != null && allowed.isPresent()) {
            var names = allowed.get();
            for (String key : input.keySet()) {
                if (key == null || !names.contains(key)) {
                    throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                            .message("未知的指标查询参数：" + LogValueUtils.identifier(key))
                            .hint("请按 query_metrics 的参数定义检查字段名。")
                            .toException();
                }
            }
        }
    }

    /** 参数转换失败只反馈字段名，原始输入及 Jackson 内部错误保留在 cause 中。 */
    Object convert(String name, Type type, Object value) {
        try {
            return mapper.convertValue(value, mapper.getTypeFactory().constructType(type));
        } catch (IllegalArgumentException exception) {
            throw BusinessErrorBuilder.forType(ErrorType.TOOL_PARAMETER_INVALID)
                    .format(name)
                    .cause(exception)
                    .toException();
        }
    }
}
