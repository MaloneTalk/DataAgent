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

import static io.github.malonetalk.common.SemanticConstants.METRIC_CANDIDATE_DISPLAY_LIMIT;

import io.github.malonetalk.model.bo.AnswerProvenanceBo.MetricUse;
import io.github.malonetalk.model.bo.MetricCandidateBo;
import io.github.malonetalk.model.bo.MetricLookupBo;
import io.github.malonetalk.model.bo.MetricResolutionBo;
import io.github.malonetalk.model.bo.MetricSummaryBo;
import io.github.malonetalk.model.bo.ToolResultBo;
import io.github.malonetalk.model.po.ColumnInfo;
import io.github.malonetalk.utils.JsonUtils;
import io.github.malonetalk.utils.MetricAliasUtils;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class MetricPromptConverter {
    private static final int DIMENSION_LIMIT = 32;
    private final MetricConverter converter;
    private final JsonUtils json;

    /** 正文与外部元数据共用检索投影。内部证据只随聊天调用传递。 */
    public ToolResultBo toToolResult(
            MetricLookupBo lookup,
            Integer datasourceId,
            Optional<String> hint,
            boolean includeDimensions,
            List<MetricUse> evidence) {
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("lookupStatus", lookup.status().name());
        metadata.put("datasourceId", datasourceId);
        metadata.put("requiresClarification", lookup.requiresClarification());
        if (lookup.status() == MetricLookupBo.Status.RESOLVED) {
            String query =
                    hint.filter(h -> h.length() <= 4096)
                            .map(MetricAliasUtils::normalize)
                            .orElse("");
            metadata.put("items", lookup.resolutions().stream().map(this::item).toList());
            if (includeDimensions) addDimensions(metadata, lookup.resolutions(), query);
            // 正文只序列化公开字段，聊天证据单独附在元数据上。
            String text = json.toJson(metadata);
            if (!evidence.isEmpty()) metadata.put("metrics", evidence);
            return new ToolResultBo(text, metadata);
        }
        if (lookup.requiresClarification()) {
            var choices = candidates(lookup.currentCandidates());
            int count = lookup.currentCandidates().size();
            metadata.put("candidates", choices);
            metadata.put("candidateCount", count);
            return new ToolResultBo(
                    "AMBIGUOUS requiresClarification=true\n" + formatChoiceQuestion(choices, count),
                    metadata);
        }
        var suggestions = lookup.suggestions().stream().map(converter::toCandidate).toList();
        metadata.put("suggestions", suggestions);
        return new ToolResultBo(
                suggestions.isEmpty()
                        ? "NOT_FOUND 请核对指标名称或 metric_key。"
                        : "NOT_FOUND 以下建议需确认后按 metric_key 检索。\n" + json.toJson(suggestions),
                metadata);
    }

    private Map<String, Object> item(MetricResolutionBo resolved) {
        var root = resolved.root();
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("metricKey", root.getMetricKey());
        item.put("name", root.getName());
        item.put("sourceTable", resolved.tableName().orElseThrow());
        resolved.timeField().ifPresent(field -> item.put("timeField", field));
        return item;
    }

    /** 同一来源只展示一次维度，排除与该表已命中指标的输出列名冲突的字段。 */
    private void addDimensions(
            Map<String, Object> metadata, List<MetricResolutionBo> resolved, String query) {
        var tables =
                resolved.stream()
                        .collect(
                                Collectors.groupingBy(
                                        r -> r.tableName().orElseThrow(),
                                        LinkedHashMap::new,
                                        Collectors.toList()));
        var dimensions = new LinkedHashMap<String, List<Map<String, String>>>();
        int limit = DIMENSION_LIMIT / tables.size();
        for (var entry : tables.entrySet()) {
            var metrics = entry.getValue();
            var outputs = new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
            metrics.forEach(r -> outputs.add(r.root().getMetricKey()));
            var columns =
                    metrics.get(0).dimensions().get().stream()
                            .filter(c -> !outputs.contains(c.getColumnName()))
                            .collect(Collectors.partitioningBy(c -> mentioned(c, query)));
            var ordered = Stream.concat(columns.get(true).stream(), columns.get(false).stream());
            dimensions.put(entry.getKey(), ordered.limit(limit).map(this::dimension).toList());
            if (columns.get(true).size() + columns.get(false).size() > limit)
                metadata.put("dimensionsTruncated", true);
        }
        metadata.put("dimensionsByTable", dimensions);
    }

    private boolean mentioned(ColumnInfo column, String query) {
        if (query.isEmpty()) return false;
        String label = MetricAliasUtils.normalize(column.getColumnDescription());
        return (!label.isEmpty() && query.contains(label))
                || query.contains(MetricAliasUtils.normalize(column.getColumnName()));
    }

    private Map<String, String> dimension(ColumnInfo column) {
        var name =
                Optional.ofNullable(column.getColumnDescription())
                        .filter(s -> !s.isBlank())
                        .map(converter::summaryDescription);
        return name.map(label -> Map.of("field", column.getColumnName(), "name", label))
                .orElseGet(() -> Map.of("field", column.getColumnName()));
    }

    /** 展示属性只随实际结果返回，避免调用方重复应用倍率。 */
    public ToolResultBo withFormats(ToolResultBo preview, List<MetricResolutionBo> resolutions) {
        var formats = new LinkedHashMap<String, Object>();
        for (var resolved : resolutions) {
            var metric = resolved.root();
            var fields = new LinkedHashMap<String, String>();
            Optional.ofNullable(metric.getValueType())
                    .ifPresent(t -> fields.put("valueType", t.name()));
            Optional.ofNullable(metric.getUnit()).ifPresent(unit -> fields.put("unit", unit));
            Optional.ofNullable(metric.getCurrencyCode())
                    .ifPresent(code -> fields.put("currencyCode", code));
            if (!fields.isEmpty()) formats.put(metric.getMetricKey(), fields);
        }
        if (formats.isEmpty()) return preview;
        var metadata = new LinkedHashMap<>(preview.metadata());
        metadata.put("metricFormats", formats);
        return new ToolResultBo(preview.text() + "\n指标展示属性 " + json.toJson(formats), metadata);
    }

    /** 目录仅提供发现指标所需的摘要，避免被当成已执行的指标证据。 */
    public ToolResultBo catalog(
            List<MetricSummaryBo> items, Optional<Integer> page, boolean hasMore) {
        String text =
                items.stream()
                        .map(
                                m ->
                                        m.metricKey()
                                                + " "
                                                + m.name()
                                                + " "
                                                + Objects.toString(m.unit(), "")
                                                + " "
                                                + Objects.toString(m.description(), ""))
                        .collect(Collectors.joining("\n"));
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("items", items);
        metadata.put("hasMore", hasMore);
        page.ifPresent(number -> metadata.put("page", number));
        String heading = page.map(p -> "指标目录第 " + p + " 页").orElse("指标目录续页");
        String next = "已到末页";
        if (hasMore) {
            String cursor = items.get(items.size() - 1).metricKey();
            metadata.put("nextCursor", cursor);
            next = "下一页请传 cursor=" + cursor;
        }
        return new ToolResultBo(heading + "，" + next + "\n" + text, metadata);
    }

    private List<MetricCandidateBo> candidates(List<MetricResolutionBo> resolutions) {
        return resolutions.stream()
                .limit(METRIC_CANDIDATE_DISPLAY_LIMIT)
                .map(MetricResolutionBo::root)
                .map(converter::toCandidate)
                .toList();
    }

    public String formatChoiceQuestion(List<MetricResolutionBo> pending) {
        return formatChoiceQuestion(candidates(pending), pending.size());
    }

    private String formatChoiceQuestion(List<MetricCandidateBo> items, int count) {
        StringBuilder text = new StringBuilder("请选择本次使用的指标，回复编号或完整 metricKey：\n");
        for (int i = 0; i < items.size(); i++) {
            var metric = items.get(i);
            text.append(i + 1)
                    .append(". ")
                    .append(metric.name())
                    .append(" [")
                    .append(metric.metricKey())
                    .append("]");
            if (metric.description() != null && !metric.description().isBlank())
                text.append(" ").append(metric.description());
            text.append('\n');
        }
        if (count > items.size()) text.append("共有 ").append(count).append(" 个候选，其他候选请使用完整 key。\n");
        return text.toString();
    }
}
