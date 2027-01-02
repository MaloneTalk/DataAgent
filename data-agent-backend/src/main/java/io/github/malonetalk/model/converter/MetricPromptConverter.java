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
import io.github.malonetalk.model.bo.MetricLookupBo.Group;
import io.github.malonetalk.model.bo.MetricResolutionBo;
import io.github.malonetalk.model.bo.MetricSearchBo;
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
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class MetricPromptConverter {
    public static final String RESTART =
            "指标或候选已变化或不可用，请从触发本轮澄清的工具调用中找回原始检索参数，在原数据源重查，省略" + " metric_key。仅在需要澄清时再次选择指标。";
    private static final String CANCEL_REASON = "本轮候选无法恢复或检索超限。";
    private static final String CANCEL_QUESTION = CANCEL_REASON + "是否取消本轮并拆分问题重新检索？如同意，请回复“取消本轮”。";
    private static final String RECOVERY_QUESTION = "是否取消本轮指标澄清，按当前需求重新检索？如同意，请回复“取消本轮”。";
    private static final int DIMENSION_LIMIT = 32;
    private final MetricConverter converter;
    private final JsonUtils json;

    private Map<String, Object> metadata(Integer datasourceId, MetricLookupBo.Status status) {
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("lookupStatus", status.name());
        metadata.put("datasourceId", datasourceId);
        metadata.put("requiresClarification", status.requiresClarification());
        return metadata;
    }

    public ToolResultBo resolved(
            Integer datasourceId,
            MetricLookupBo lookup,
            MetricSearchBo search,
            boolean includeDimensions,
            List<MetricUse> evidence) {
        var metadata = metadata(datasourceId, MetricLookupBo.Status.RESOLVED);
        var resolved = lookup.resolutions();
        var items = resolved.stream().map(r -> converter.toCandidate(r, true)).toList();
        metadata.put("items", items);
        // 正文只展示用户核对和执行需要的业务信息，程序仍可读取命中来源、计算类型等元数据。
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("lookupStatus", MetricLookupBo.Status.RESOLVED.name());
        body.put("items", resolved.stream().map(r -> converter.toCandidate(r, false)).toList());
        if (includeDimensions && !search.dimensionHints().isEmpty()) {
            addDimensions(body, resolved, search.dimensionHints());
            metadata.put("dimensionsByTable", body.get("dimensionsByTable"));
            if (body.containsKey("dimensionsTruncated")) metadata.put("dimensionsTruncated", true);
        }
        String text = json.toJson(body);
        if (!evidence.isEmpty()) metadata.put("metrics", evidence);
        return new ToolResultBo(text, metadata);
    }

    public ToolResultBo ambiguous(
            Integer datasourceId, Group<MetricResolutionBo> group, Optional<String> choiceId) {
        var metadata = metadata(datasourceId, MetricLookupBo.Status.AMBIGUOUS);
        var choices = candidates(group.candidates());
        int count = group.candidates().size();
        if (!group.term().isEmpty()) metadata.put("matchedTerm", group.term());
        metadata.put("candidates", choices);
        metadata.put("candidateCount", count);
        choiceId.ifPresent(id -> metadata.put("choiceId", id));
        return new ToolResultBo(
                "AMBIGUOUS"
                        + choiceId.map(id -> " choiceId=" + id).orElse("")
                        + "\n"
                        + formatChoiceQuestion(group.term(), choices, count),
                metadata);
    }

    /** 仅向外部调用者提供取消标识，聊天取消必须来自本次绑定的提问。 */
    public ToolResultBo cancelRequired(Integer datasourceId, Optional<String> choiceId) {
        var metadata = metadata(datasourceId, MetricLookupBo.Status.CANCEL_REQUIRED);
        return new ToolResultBo(
                "CANCEL_REQUIRED " + CANCEL_REASON + cancelAction(metadata, choiceId), metadata);
    }

    /** 无法找回原始检索参数时复用当前组的标识，用户同意前仍然保留阻塞。 */
    private String cancelAction(Map<String, Object> metadata, Optional<String> choiceId) {
        if (choiceId.isEmpty()) return "请用 ask_user 询问用户是否取消本轮。";
        metadata.put("choiceId", choiceId.get());
        return "请先征得用户同意，再向指标确认工具传 choice_id 和 cancel=true，省略 metric_key。当前 choiceId="
                + choiceId.get();
    }

    public ToolResultBo rereadRequired(
            Integer datasourceId, String key, Optional<String> choiceId) {
        var metadata = metadata(datasourceId, MetricLookupBo.Status.REREAD_REQUIRED);
        metadata.put("confirmedMetricKey", key);
        return new ToolResultBo(
                "REREAD_REQUIRED "
                        + rereadInstruction(key)
                        + "若找不回原始检索参数，"
                        + cancelAction(metadata, choiceId),
                metadata);
    }

    public String rereadInstruction(String key) {
        return "用户已选择 confirmedMetricKey="
                + json.toJson(key)
                + "。请在同一数据源用此 metric_key 和触发本轮澄清的原始检索参数重读，无需重复确认。"
                + "仅在需要澄清时询问下一组，取得 RESOLVED 后再继续。";
    }

    public ToolResultBo notFound(Integer datasourceId) {
        var metadata = metadata(datasourceId, MetricLookupBo.Status.NOT_FOUND);
        return new ToolResultBo("NOT_FOUND 请核对指标名称或 metric_key。", metadata);
    }

    public ToolResultBo incomplete(Integer datasourceId, MetricLookupBo lookup) {
        if (lookup.targets().isEmpty()) return notFound(datasourceId);
        var metadata = metadata(datasourceId, lookup.status());
        metadata.put("targets", lookup.targets());
        return new ToolResultBo(
                json.toJson(
                        Map.of(
                                "lookupStatus",
                                lookup.status().name(),
                                "targets",
                                lookup.targets())),
                metadata);
    }

    /** 已失效的选择不回显指标名称或 key，也不能返回仍可读的部分结果。 */
    public ToolResultBo invalidated(Integer datasourceId, Optional<String> choiceId) {
        var metadata = metadata(datasourceId, MetricLookupBo.Status.NOT_FOUND);
        metadata.put("restartRequired", true);
        return new ToolResultBo(
                "NOT_FOUND " + RESTART + "若找不回原始检索参数，" + cancelAction(metadata, choiceId),
                metadata);
    }

    /** 同一来源只展示一次维度，排除与该表已命中指标的输出列名冲突的字段。 */
    private void addDimensions(
            Map<String, Object> metadata, List<MetricResolutionBo> resolved, List<String> hints) {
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
                    metrics.get(0).dimensions().stream()
                            .filter(c -> !outputs.contains(c.getColumnName()))
                            .filter(c -> matchesDimension(c, hints))
                            .limit(limit + 1L)
                            .toList();
            dimensions.put(
                    entry.getKey(), columns.stream().limit(limit).map(this::dimension).toList());
            if (columns.size() > limit) metadata.put("dimensionsTruncated", true);
        }
        metadata.put("dimensionsByTable", dimensions);
    }

    private boolean matchesDimension(ColumnInfo column, List<String> hints) {
        String label = MetricAliasUtils.normalize(column.getColumnDescription());
        String name = MetricAliasUtils.normalize(column.getColumnName());
        return hints.stream().anyMatch(h -> name.equals(h) || label.contains(h));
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
                                        String.join(
                                                " ",
                                                m.metricKey(),
                                                m.name(),
                                                Objects.toString(m.unit(), ""),
                                                Objects.toString(m.description(), "")))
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
                .map(r -> converter.toCandidate(r, false))
                .toList();
    }

    /** 已确认或已失效时只询问是否取消，避免重复选择或要求用户还原检索词。 */
    public String recoveryQuestion(boolean cancelRequired) {
        return cancelRequired ? CANCEL_QUESTION : RECOVERY_QUESTION;
    }

    public String formatChoiceQuestion(Group<MetricResolutionBo> group) {
        return formatChoiceQuestion(
                group.term(), candidates(group.candidates()), group.candidates().size());
    }

    private String formatChoiceQuestion(String term, List<MetricCandidateBo> items, int count) {
        StringBuilder text = new StringBuilder();
        if (!term.isEmpty()) text.append("“").append(term).append("”匹配到多个指标，哪个符合你需要的口径？");
        else text.append("请选择本次使用的指标。");
        text.append("请回复编号或完整 metricKey。数字 key 请写成 key=数字，若有歧义请用编号。若口径都不符或要放弃本轮，请回复“取消本轮”。\n");
        for (int i = 0; i < items.size(); i++) {
            var metric = items.get(i);
            text.append(i + 1)
                    .append(". ")
                    .append(metric.name())
                    .append(" [")
                    .append(metric.metricKey())
                    .append("]");
            if (metric.valueType() != null)
                text.append(" ").append(metric.valueType().getDescription());
            if (metric.unit() != null) text.append(" 单位 ").append(metric.unit());
            if (metric.currencyCode() != null) text.append(" 币种 ").append(metric.currencyCode());
            text.append(" 来源表 ").append(metric.sourceTable());
            if (metric.timeField() != null) text.append(" 时间列 ").append(metric.timeField());
            if (metric.description() != null && !metric.description().isBlank())
                text.append(" ").append(metric.description());
            text.append('\n');
        }
        if (count > items.size())
            text.append("共有 ").append(count).append(" 个候选，其他候选请用 key=完整标识。\n");
        return text.toString();
    }
}
