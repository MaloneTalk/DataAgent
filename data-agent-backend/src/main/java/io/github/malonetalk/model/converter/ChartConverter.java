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
package io.github.malonetalk.model.converter;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.ChartPayloadBo;
import io.github.malonetalk.model.bo.ChartSpecBo;
import io.github.malonetalk.model.bo.QueryResult;
import io.github.malonetalk.model.bo.QuerySnapshotBo;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
@RequiredArgsConstructor
public class ChartConverter {
    private static final int MAX_CHART_BYTES = 256 * 1024;
    private final ObjectMapper objectMapper;

    public QuerySnapshotBo querySnapshot(String sql, QueryResult result) {
        List<Map<String, Object>> rows = result.rows().stream().map(this::jsonRow).toList();
        return QuerySnapshotBo.builder()
                .resultId(UUID.randomUUID().toString())
                .originalSql(sql)
                .result(
                        new QueryResult(
                                result.columns(), rows, result.totalRows(), result.truncated()))
                .queriedAt(Instant.now().toString())
                .build();
    }

    public Map<String, Object> toMetadata(Object value) {
        return objectMapper.convertValue(value, new TypeReference<>() {});
    }

    public Map<String, Object> toMetadata(ChartPayloadBo chart) {
        var spec = chart.spec();
        List<Map<String, Object>> rows =
                chart.rows().stream()
                        .map(
                                row -> {
                                    Map<String, Object> converted = new LinkedHashMap<>(row);
                                    if (!"scatter".equals(spec.chartType())) {
                                        converted.computeIfPresent(
                                                spec.xField(), (field, value) -> value.toString());
                                    }
                                    if (StringUtils.hasText(spec.seriesField())) {
                                        converted.computeIfPresent(
                                                spec.seriesField(),
                                                (field, value) -> value.toString());
                                    }
                                    return converted;
                                })
                        .toList();
        var metadata = toMetadata((Object) chart.toBuilder().rows(rows).build());
        try {
            if (objectMapper.writeValueAsBytes(metadata).length > MAX_CHART_BYTES) {
                throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                        .message("Chart data exceeds 256 KiB. Aggregate the data or export a file.")
                        .toException();
            }
            return metadata;
        } catch (JsonProcessingException exception) {
            throw BusinessErrorBuilder.forType(ErrorType.OPERATION_FAILED)
                    .message("Failed to serialize chart data.")
                    .cause(exception)
                    .toException();
        }
    }

    private Map<String, Object> jsonRow(Map<String, Object> row) {
        Map<String, Object> converted = new LinkedHashMap<>();
        row.forEach(
                (field, value) ->
                        converted.put(
                                field,
                                value == null
                                                || value instanceof String
                                                || value instanceof Number
                                                || value instanceof Boolean
                                        ? value
                                        : value.toString()));
        return converted;
    }

    /** 仅投影被图表使用的字段；授权和数据规则由调用方完成。 */
    public ChartPayloadBo toPayload(
            String resultId, String sourceResultId, ChartSpecBo spec, QueryResult result) {
        Set<String> fields = new LinkedHashSet<>();
        fields.add(spec.xField());
        fields.addAll(spec.yFields());
        if (StringUtils.hasText(spec.seriesField())) fields.add(spec.seriesField());
        var rows =
                result.rows().stream()
                        .map(
                                row -> {
                                    Map<String, Object> values = new LinkedHashMap<>();
                                    fields.forEach(field -> values.put(field, row.get(field)));
                                    return values;
                                })
                        .toList();
        return ChartPayloadBo.builder()
                .resultId(resultId)
                .sourceResultId(sourceResultId)
                .spec(spec)
                .rows(rows)
                .build();
    }
}
