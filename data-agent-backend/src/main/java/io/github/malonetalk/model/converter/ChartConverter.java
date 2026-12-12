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

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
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

    /** 会话仅保留已发布图表的轻量引用；完整数据只在授权后的展示响应中组装。 */
    public Map<String, Object> toReference(ChartPayloadBo chart) {
        return Map.of(
                "resultId", chart.resultId(),
                "sourceResultId", chart.sourceResultId(),
                "storedExternally", true);
    }

    /** 只还原旧会话中的图表规格和来源，不反序列化或信任其内联数据行。 */
    public ChartPayloadBo toDescription(Map<?, ?> metadata) {
        Map<String, Object> description = new LinkedHashMap<>();
        description.put("resultId", metadata.get("resultId"));
        description.put("sourceResultId", metadata.get("sourceResultId"));
        description.put("spec", metadata.get("spec"));
        description.put("rows", List.of());
        return objectMapper.convertValue(description, ChartPayloadBo.class);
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
        return toMetadata((Object) chart.toBuilder().rows(rows).build());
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
