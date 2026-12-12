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
package io.github.malonetalk.helper.asset;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.ChartSpecBo;
import io.github.malonetalk.model.bo.QueryResult;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

/** 图表规格与结果数据的公共校验；只检查输入快照，不查询数据或替代来源 SQL 的重新授权。 */
@Component
@RequiredArgsConstructor
public class ChartValidationHelper {
    private static final Set<String> CHART_TYPES = Set.of("bar", "line", "pie", "scatter");
    private static final int MAX_SERIES = 20;
    private static final int MAX_CHART_BYTES = 256 * 1024;
    private final ObjectMapper objectMapper;

    /** 校验图表类型、标题及字段配置；饼图仅允许单个度量且不允许额外分组。 */
    public void validateSpec(String resultId, ChartSpecBo spec) {
        if (spec == null
                || !StringUtils.hasText(resultId)
                || !StringUtils.hasText(spec.chartType())
                || !CHART_TYPES.contains(spec.chartType())
                || !StringUtils.hasText(spec.title())
                || !StringUtils.hasText(spec.xField())
                || CollectionUtils.isEmpty(spec.yFields())
                || spec.yFields().stream().anyMatch(field -> !StringUtils.hasText(field))) {
            throw invalid(
                    "Specify a result_id, chart_type (bar/line/pie/scatter), title, x_field and"
                            + " y_fields.");
        }
        if (new HashSet<>(spec.yFields()).size() != spec.yFields().size()) {
            throw invalid("y_fields must not contain duplicate fields.");
        }
        if ("pie".equals(spec.chartType())
                && (spec.yFields().size() != 1 || StringUtils.hasText(spec.seriesField()))) {
            throw invalid("Pie charts require exactly one y field and no series_field.");
        }
    }

    /** 对已校验的规格检查行数、字段存在性、数值、维度唯一性和系列上限。 */
    public void validateData(ChartSpecBo spec, QueryResult result) {
        validateShape(spec, result);
        for (String field : spec.yFields()) validateNumbers(result, spec, field);
        validateDimensions(spec, result);
    }

    /** 对最终展示格式校验字节上限，防止图表响应或报告内嵌内容超过原有 256 KiB 边界。 */
    public void validatePayload(Map<String, Object> payload) {
        try {
            if (objectMapper.writeValueAsBytes(payload).length > MAX_CHART_BYTES)
                throw invalid("Chart data exceeds 256 KiB. Aggregate the data or export a file.");
        } catch (JsonProcessingException exception) {
            throw BusinessErrorBuilder.forType(ErrorType.OPERATION_FAILED)
                    .message("Failed to serialize chart data.")
                    .cause(exception)
                    .toException();
        }
    }

    private void validateShape(ChartSpecBo spec, QueryResult result) {
        if (result.rows().size() > 2_000) {
            throw invalid(
                    "Charts support at most 2000 rows. Aggregate the data in SQL or Python; export"
                            + " detailed data instead.");
        }
        if (result.rows().isEmpty()) throw invalid("Query result is empty.");
        var fields = new HashSet<>(spec.yFields());
        fields.add(spec.xField());
        if (StringUtils.hasText(spec.seriesField())) fields.add(spec.seriesField());
        if (!result.columns().containsAll(fields))
            throw invalid("Chart fields must exist in the query result.");
    }

    private void validateDimensions(ChartSpecBo spec, QueryResult result) {
        Set<List<Object>> dimensions = new HashSet<>();
        Set<Object> groups = new HashSet<>();
        for (Map<String, Object> row : result.rows()) {
            Object x =
                    requireDimension(
                            row,
                            spec.xField(),
                            "x_field contains null. Handle missing dimensions in SQL.");
            Object group =
                    StringUtils.hasText(spec.seriesField())
                            ? requireDimension(
                                    row,
                                    spec.seriesField(),
                                    "series_field contains null. Handle it in SQL.")
                            : "";
            groups.add(group);
            if ((long) groups.size() * spec.yFields().size() > MAX_SERIES) {
                throw invalid(
                        "Charts support at most "
                                + MAX_SERIES
                                + " series. Reduce y_fields or filter series_field in SQL.");
            }
            if ("scatter".equals(spec.chartType())) {
                if (!(x instanceof Number number) || !Double.isFinite(number.doubleValue())) {
                    throw invalid("Scatter charts require a numeric x_field.");
                }
            } else if (!dimensions.add(List.of(x, group))) {
                throw invalid(
                        "Duplicate chart dimensions. Aggregate by x_field and series_field in"
                                + " SQL.");
            }
        }
    }

    private Object requireDimension(Map<String, Object> row, String field, String message) {
        return Optional.ofNullable(row.get(field)).orElseThrow(() -> invalid(message));
    }

    private void validateNumbers(QueryResult result, ChartSpecBo spec, String field) {
        boolean hasUsableValue = false;
        boolean pie = "pie".equals(spec.chartType());
        for (Map<String, Object> row : result.rows()) {
            Optional<Object> value = Optional.ofNullable(row.get(field));
            if (value.isEmpty() && Set.of("bar", "line").contains(spec.chartType())) continue;
            Number number =
                    value.filter(Number.class::isInstance)
                            .map(Number.class::cast)
                            .filter(candidate -> Double.isFinite(candidate.doubleValue()))
                            .orElseThrow(() -> invalid("Chart measure must be numeric: " + field));
            if (pie && number.doubleValue() < 0) {
                throw invalid("Pie charts cannot contain negative values.");
            }
            hasUsableValue |= !pie || number.doubleValue() > 0;
        }
        if (!hasUsableValue)
            throw invalid(
                    pie
                            ? "Pie charts require at least one positive value."
                            : "Chart measure has no numeric values: " + field);
    }

    private BusinessException invalid(String message) {
        return BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST).message(message).toException();
    }
}
