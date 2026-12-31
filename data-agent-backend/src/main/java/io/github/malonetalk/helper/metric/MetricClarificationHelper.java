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
package io.github.malonetalk.helper.metric;

import static io.github.malonetalk.common.SemanticConstants.METRIC_CANDIDATE_DISPLAY_LIMIT;
import static io.github.malonetalk.common.SemanticConstants.METRIC_HINT_LIMIT;

import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.MetricChoiceBo;
import io.github.malonetalk.model.bo.MetricChoiceBo.Pending;
import io.github.malonetalk.model.bo.MetricLookupBo.Group;
import io.github.malonetalk.model.bo.MetricLookupBo.Matches;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.po.MetricClarificationPo;
import io.github.malonetalk.utils.MetricAliasUtils;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 会话内指标选择规则。调用方持有行锁并负责保存变更。 */
public final class MetricClarificationHelper {
    private MetricClarificationHelper() {}

    public static boolean hasPending(MetricClarificationPo state) {
        // 待选择、已确认待重读、失效待重查均绑定数据源。
        return state.getDatasourceId() != 0;
    }

    public static BusinessException required() {
        return BusinessErrorBuilder.forType(ErrorType.METRIC_CLARIFICATION_REQUIRED)
                .message("请先完成当前会话的指标澄清，确认前不能执行数据操作")
                .hint("在原数据源仅用原始 hint 重新检索，按返回状态完成确认和重读。")
                .toException();
    }

    /** 替换或撤销候选时一并作废已选 key 和旧问题，防止旧回复确认新版本。 */
    public static void resetChoice(MetricClarificationPo state) {
        state.setConfirmedMetricKey("");
        state.setQuestionToolCallId("");
    }

    public static void clear(MetricClarificationPo state) {
        state.setDatasourceId(0);
        state.setCandidatesJson("[]");
        resetChoice(state);
    }

    public static void requireLookupInput(
            ToolCallContext context, Optional<String> metricKey, Optional<String> hint) {
        if (context.userId() == null
                || context.sessionId() == null
                || context.sessionId().isBlank()
                || context.sessionId().length() > 255) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("指标查询需要有效的用户和会话")
                    .toException();
        }
        if (metricKey.filter(value -> !value.isBlank()).isEmpty()
                && hint.filter(value -> !value.isBlank()).isEmpty()) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("metric_key 和 hint 至少填写一项")
                    .toException();
        }
        if (hint.filter(h -> h.length() > METRIC_HINT_LIMIT).isPresent())
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("指标检索 hint 最多 " + METRIC_HINT_LIMIT + " 个字符")
                    .toException();
    }

    public static void forgetConflicts(
            Map<String, MetricChoiceBo> versions, Integer datasourceId, Pending choices) {
        // 新歧义使冲突候选的旧确认失效，禁止用先前读取过的另一个 key 跳过本次选择。
        choices.groups().stream()
                .flatMap(group -> group.candidates().stream())
                .forEach(c -> versions.remove(versionKey(datasourceId, c)));
    }

    /** 合并所有已选版本，返回是否需要更新已读记录。 */
    public static boolean mergeVersions(
            Map<String, MetricChoiceBo> versions,
            Integer datasourceId,
            List<MetricChoiceBo> selected) {
        boolean changed = false;
        for (var version : selected) {
            var old = versions.put(versionKey(datasourceId, version), version);
            if (!version.equals(old)) changed = true;
        }
        return changed;
    }

    public static void requireVersions(
            Map<String, MetricChoiceBo> known,
            Integer datasourceId,
            List<MetricChoiceBo> versions) {
        for (var version : versions) {
            if (!version.equals(known.get(versionKey(datasourceId, version)))) {
                throw BusinessErrorBuilder.forType(ErrorType.METRIC_RESOLUTION_STALE)
                        .message("当前会话未读取该指标或口径已变化：" + version.metricKey())
                        .toException();
            }
        }
    }

    private static String versionKey(Integer datasourceId, MetricChoiceBo version) {
        return datasourceId + ":" + version.metricKey();
    }

    /** 只消费已确认并按同一 key 重读的当前组。链式交叉中不相交的词仍须参与后续选择。 */
    public static Pending advance(Pending pending, String confirmed) {
        var current = pending.groups().get(0);
        var chosen = byKey(current.candidates(), confirmed).orElseThrow();
        // 同一 key 匹配多个交叉短语时，先合并已选项去重。若仍有不同的指标组合，请用户拆分问题。
        var options =
                MetricMatcher.remaining(current.overlaps(), chosen.metricKey())
                        .map(remaining -> mergeSelection(pending, chosen, remaining))
                        .distinct()
                        .limit(2)
                        .toList();
        return options.size() == 1 ? options.get(0) : Pending.cancelRequest();
    }

    private static Pending mergeSelection(
            Pending pending, MetricChoiceBo chosen, Matches remaining) {
        var selected = new LinkedHashSet<>(pending.selected());
        selected.add(chosen);
        var groups = new LinkedHashSet<Group<MetricChoiceBo>>();
        if (!remaining.candidates().isEmpty() || !remaining.conflicts().isEmpty()) {
            var byKey =
                    pending.current().stream()
                            .collect(
                                    Collectors.toMap(
                                            MetricChoiceBo::metricKey, Function.identity()));
            remaining.candidates().forEach(key -> selected.add(byKey.get(key)));
            remaining.conflicts().forEach(group -> groups.add(group.map(byKey::get)));
        }
        groups.addAll(pending.groups().subList(1, pending.groups().size()));
        return new Pending(
                pending.hintHash(),
                pending.matchHash(),
                "",
                List.copyOf(selected),
                List.copyOf(groups));
    }

    public static Optional<MetricChoiceBo> selectChoice(
            List<MetricChoiceBo> candidates, String reply) {
        String raw = reply.strip();
        // 数字按界面显示的编号解释。显式 key= 可选择数字 key 或未展示的候选。
        if (raw.regionMatches(true, 0, "key=", 0, 4)) {
            var literal = byKey(candidates, raw);
            var explicit = byKey(candidates, raw.substring(4).strip());
            // key= 本身也可能是标识的一部分。存在两种解释时须重新选择。
            if (literal.isPresent() && explicit.isPresent()) return Optional.empty();
            return literal.or(() -> explicit);
        }
        String normalized = MetricAliasUtils.normalize(raw);
        // “选2”也可能是完整 key。只有纯数字始终按界面编号解释。
        if (!normalized.matches("[0-9]+")) {
            var exact = byKey(candidates, raw);
            if (exact.isPresent()) return exact;
        }
        String choice = normalized.replaceFirst("^(请选择|选择|选)\\s*", "");
        int displayed = Math.min(candidates.size(), METRIC_CANDIDATE_DISPLAY_LIMIT);
        for (int i = 0; i < displayed; i++) {
            if (choice.equals(Integer.toString(i + 1))) return Optional.of(candidates.get(i));
        }
        return Optional.empty();
    }

    private static Optional<MetricChoiceBo> byKey(List<MetricChoiceBo> candidates, String key) {
        return candidates.stream().filter(c -> c.metricKey().equalsIgnoreCase(key)).findFirst();
    }
}
