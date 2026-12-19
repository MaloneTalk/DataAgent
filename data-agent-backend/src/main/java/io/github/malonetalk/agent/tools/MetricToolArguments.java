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
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.cfg.CoercionAction;
import com.fasterxml.jackson.databind.cfg.CoercionInputShape;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.type.LogicalType;
import io.agentscope.core.tool.ToolCallParam;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.utils.LogValueUtils;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/** 指标查询独立绑定 JSON，其他工具沿用默认转换规则。 */
public final class MetricToolArguments {
    private MetricToolArguments() {}

    private static final ObjectMapper MAPPER =
            JsonMapper.builder()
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
    public static Map<String, Object> parse(String json) {
        if (json == null || json.isBlank()) return Map.of();
        try {
            Map<String, Object> input =
                    MAPPER.readerForMapOf(Object.class)
                            .with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
                            .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                            .readValue(json);
            return Optional.ofNullable(input).orElseGet(Map::of);
        } catch (JsonProcessingException exception) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("指标查询参数必须是 JSON 对象")
                    .cause(exception)
                    .toException();
        }
    }

    static Map<String, Object> sdkInput(ToolCallParam param) {
        var input = param.getInput();
        var block = param.getToolUseBlock();
        if (block == null
                || !input.containsKey("filters")
                || block.getInput() == null
                || !Objects.equals(input.get("filters"), block.getInput().get("filters")))
            return input;
        // 只还原 SDK 从原文解析的过滤条件，不覆盖执行器合并或改写过的参数。
        var raw = parse(block.getContent());
        if (!raw.containsKey("filters")) return input;
        var restored = new HashMap<>(input);
        restored.put("filters", raw.get("filters"));
        return restored;
    }

    static ObjectMapper checkedMapper(Map<String, Object> input, List<String> names) {
        if (input != null) {
            for (String key : input.keySet()) {
                if (key == null || !names.contains(key)) {
                    throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                            .message("未知的指标查询参数：" + LogValueUtils.identifier(key))
                            .hint("请按 query_metrics 的参数定义检查字段名。")
                            .toException();
                }
            }
        }
        return MAPPER;
    }
}
