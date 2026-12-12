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
package io.github.malonetalk.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.message.Msg;
import io.github.malonetalk.agent.ToolCallContext;
import io.github.malonetalk.agent.datasource.QueryResult;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.model.bo.ChartPayloadBo;
import io.github.malonetalk.model.bo.ChartSpecBo;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class ChartService {
    private static final Set<String> CHART_TYPES = Set.of("bar", "line", "pie", "scatter");
    private static final int MAX_SERIES = 20;
    private final QueryResultService results;
    private final ObjectMapper objectMapper;

    public ChartPayloadBo generate(
            String resultId, ChartSpecBo spec, List<Msg> messages, ToolCallContext context) {
        validateSpec(resultId, spec);
        var snapshot = results.resolve(resultId, messages, context);
        validateData(spec, snapshot.result());
        Set<String> fields = new LinkedHashSet<>();
        fields.add(spec.xField());
        fields.addAll(spec.yFields());
        if (StringUtils.hasText(spec.seriesField())) fields.add(spec.seriesField());
        var rows =
                snapshot.result().rows().stream()
                        .map(
                                row -> {
                                    Map<String, Object> values = new LinkedHashMap<>();
                                    fields.forEach(field -> values.put(field, row.get(field)));
                                    return values;
                                })
                        .toList();
        return ChartPayloadBo.builder()
                .resultId(UUID.randomUUID().toString())
                .sourceResultId(resultId)
                .spec(spec)
                .rows(rows)
                .build();
    }

    public ChartPayloadBo resolve(String resultId, List<Msg> messages, ToolCallContext context) {
        var block = results.find(resultId, ChartPayloadBo.METADATA_KEY, messages);
        var chart =
                objectMapper.convertValue(
                        block.getMetadata().get(ChartPayloadBo.METADATA_KEY), ChartPayloadBo.class);
        // Revalidate the source and current permissions before reusing a saved chart.
        return generate(chart.sourceResultId(), chart.spec(), messages, context).toBuilder()
                .resultId(chart.resultId())
                .build();
    }

    private void validateSpec(String resultId, ChartSpecBo spec) {
        if (!StringUtils.hasText(resultId)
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

    private void validateData(ChartSpecBo spec, QueryResult result) {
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

        for (String field : spec.yFields()) validateNumbers(result, spec, field);
        Set<List<Object>> dimensions = new HashSet<>();
        Set<Object> groups = new HashSet<>();
        for (Map<String, Object> row : result.rows()) {
            Object x =
                    Optional.ofNullable(row.get(spec.xField()))
                            .orElseThrow(
                                    () ->
                                            invalid(
                                                    "x_field contains null. Handle missing"
                                                            + " dimensions in SQL."));
            Object group =
                    StringUtils.hasText(spec.seriesField())
                            ? Optional.ofNullable(row.get(spec.seriesField()))
                                    .orElseThrow(
                                            () ->
                                                    invalid(
                                                            "series_field contains null. Handle it"
                                                                    + " in SQL."))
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
        return BusinessException.of(ErrorCode.BAD_REQUEST, message);
    }
}
