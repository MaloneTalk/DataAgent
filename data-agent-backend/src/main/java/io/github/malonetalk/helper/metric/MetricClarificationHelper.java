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

import io.github.malonetalk.model.bo.MetricChoiceBo;
import io.github.malonetalk.model.bo.MetricChoiceBo.Pending;
import io.github.malonetalk.model.bo.MetricLookupBo.Group;
import io.github.malonetalk.model.po.MetricClarificationPo;
import io.github.malonetalk.utils.MetricAliasUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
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

    public static String versionKey(Integer datasourceId, MetricChoiceBo version) {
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
        String normalized = MetricAliasUtils.normalize(reply);
        // Exact keys take precedence over numeric choices.
        var byKey =
                candidates.stream()
                        .filter(candidate -> candidate.metricKey().equalsIgnoreCase(reply.strip()))
                        .toList();
        if (byKey.size() == 1) return Optional.of(byKey.get(0));
        String choice = normalized.replaceFirst("^(请选择|选择|选)\\s*", "");
        return IntStream.range(0, Math.min(candidates.size(), METRIC_CANDIDATE_DISPLAY_LIMIT))
                .filter(
                        i ->
                                choice.equals(Integer.toString(i + 1))
                                        || choice.equals(Character.toString('a' + i)))
                .mapToObj(candidates::get)
                .findFirst();
    }
}
