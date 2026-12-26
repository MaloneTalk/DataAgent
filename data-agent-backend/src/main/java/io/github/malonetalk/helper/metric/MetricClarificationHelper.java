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
package io.github.malonetalk.helper.metric;

import static io.github.malonetalk.common.SemanticConstants.METRIC_CANDIDATE_DISPLAY_LIMIT;
import static io.github.malonetalk.common.SemanticConstants.METRIC_HINT_LIMIT;

import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.MetricChoiceBo;
import io.github.malonetalk.model.bo.MetricChoiceBo.Pending;
import io.github.malonetalk.model.bo.MetricLookupBo.Group;
import io.github.malonetalk.model.bo.MetricResolutionBo;
import io.github.malonetalk.model.po.MetricClarificationPo;
import io.github.malonetalk.utils.MetricAliasUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** 会话内指标选择规则。调用方持有行锁并负责保存变更。 */
public final class MetricClarificationHelper {
    private MetricClarificationHelper() {}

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

    public static void requireLookupInput(Optional<String> metricKey, Optional<String> hint) {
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

    /** 同名 key 删除重建后不再是原候选。仅保留本轮授权且 ID、key 都吻合的定义。 */
    public static Map<Integer, MetricResolutionBo> availableDefinitions(
            Pending stored, List<MetricResolutionBo> readable) {
        var keys =
                stored.all()
                        .distinct()
                        .collect(Collectors.toMap(MetricChoiceBo::id, MetricChoiceBo::metricKey));
        return readable.stream()
                .filter(r -> r.root().getMetricKey().equalsIgnoreCase(keys.get(r.root().getId())))
                .collect(Collectors.toMap(r -> r.root().getId(), r -> r));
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
                        .hint("请在同一会话和数据源用 get_metric_caliber 重新读取该 metric_key，取得 RESOLVED 后再查询。")
                        .toException();
            }
        }
    }

    private static String versionKey(Integer datasourceId, MetricChoiceBo version) {
        return datasourceId + ":" + version.metricKey();
    }

    /** 已选项或整组候选失效时终止本轮，禁止把剩余部分标为完整命中。 */
    public static Pending refresh(Pending stored, Map<Integer, MetricChoiceBo> readable) {
        var groups = new ArrayList<Group<MetricChoiceBo>>();
        for (var group : stored.groups()) {
            var available =
                    group.candidates().stream()
                            .map(c -> readable.get(c.id()))
                            .filter(Objects::nonNull)
                            .toList();
            if (available.isEmpty()) return Pending.EMPTY;
            groups.add(new Group<>(group.term(), available));
        }
        var selected = new ArrayList<MetricChoiceBo>();
        for (var choice : stored.selected()) {
            var current = readable.get(choice.id());
            if (current == null) return Pending.EMPTY;
            // 版本变化的已选项需再次确认，不能随其他组直接写入新版本。
            if (choice.equals(current)) selected.add(current);
            else groups.add(new Group<>("", List.of(current)));
        }
        if (!stored.choiceId().isEmpty()
                && stored.groups().equals(groups)
                && stored.selected().equals(selected)) return stored;
        return Pending.start(stored.searchVersion(), selected, groups);
    }

    /** 只消费用户已确认并按同一 key 重读的当前组，模型改传其他 key 不能跳过选择。 */
    public static Pending advance(Pending pending, String confirmed, Optional<String> metricKey) {
        if (confirmed.isEmpty()
                || metricKey.filter(key -> key.strip().equalsIgnoreCase(confirmed)).isEmpty())
            return pending;
        var choice =
                pending.current().stream()
                        .filter(c -> c.metricKey().equalsIgnoreCase(confirmed))
                        .findFirst()
                        .orElseThrow();
        var selected = new ArrayList<>(pending.selected());
        if (!selected.contains(choice)) selected.add(choice);
        return Pending.start(
                pending.searchVersion(),
                selected,
                pending.groups().subList(1, pending.groups().size()));
    }

    public static Optional<MetricChoiceBo> selectChoice(
            List<MetricChoiceBo> candidates, String reply) {
        String raw = reply.strip();
        // 数字按界面显示的编号解释。显式 key= 可选择数字 key 或未展示的候选。
        if (raw.regionMatches(true, 0, "key=", 0, 4))
            return byKey(candidates, raw.substring(4).strip());
        String choice = MetricAliasUtils.normalize(raw).replaceFirst("^(请选择|选择|选)\\s*", "");
        int displayed = Math.min(candidates.size(), METRIC_CANDIDATE_DISPLAY_LIMIT);
        for (int i = 0; i < displayed; i++) {
            if (choice.equals(Integer.toString(i + 1))) return Optional.of(candidates.get(i));
        }
        // 超出展示范围的编号不得意外确认同名 key。非数字沿用完整 key 优先的规则。
        if (choice.matches("[0-9]+")) return Optional.empty();
        var exact = byKey(candidates, raw);
        if (exact.isPresent()) return exact;
        return IntStream.range(0, displayed)
                .filter(i -> choice.equals(Character.toString('a' + i)))
                .mapToObj(candidates::get)
                .findFirst();
    }

    private static Optional<MetricChoiceBo> byKey(List<MetricChoiceBo> candidates, String key) {
        return candidates.stream().filter(c -> c.metricKey().equalsIgnoreCase(key)).findFirst();
    }
}
