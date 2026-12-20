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

import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.tool.ToolCallParam;
import io.github.malonetalk.common.ToolCallConstants;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.utils.LogValueUtils;
import java.lang.reflect.Type;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** 注册时确定参数策略，REST 和 SDK 共用相同的字段校验、类型转换和 Schema 约束。 */
public final class ToolArgumentBinding {
    record BoundParameter(
            String name, boolean required, Type type, int index, String description) {}

    private final List<BoundParameter> parameters;
    private final ObjectMapper mapper;
    private final Optional<Set<String>> allowed;

    ToolArgumentBinding(String name, ObjectMapper defaults, List<BoundParameter> parameters) {
        this.parameters = List.copyOf(parameters);
        boolean strict = ToolCallConstants.QUERY_METRICS.equals(name);
        mapper = strict ? MetricToolInput.MAPPER : defaults;
        allowed =
                strict
                        ? Optional.of(
                                parameters.stream()
                                        .map(BoundParameter::name)
                                        .filter(Objects::nonNull)
                                        .collect(Collectors.toUnmodifiableSet()))
                        : Optional.empty();
    }

    List<BoundParameter> parameters() {
        return parameters;
    }

    public Map<String, Object> sdkInput(ToolCallParam param) {
        return allowed.isPresent() ? MetricToolInput.sdkInput(param) : param.getInput();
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
