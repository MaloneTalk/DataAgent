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

import static io.github.malonetalk.common.SemanticConstants.METRIC_CANDIDATE_LIMIT;
import static io.github.malonetalk.common.SemanticConstants.METRIC_GROUP_LIMIT;
import static io.github.malonetalk.common.SemanticConstants.METRIC_QUERY_LIMIT;

import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.MetricLookupBo.Group;
import io.github.malonetalk.model.bo.MetricLookupBo.Hit;
import io.github.malonetalk.model.bo.MetricLookupBo.MatchField;
import io.github.malonetalk.model.bo.MetricLookupBo.Matches;
import io.github.malonetalk.model.bo.MetricLookupBo.TermKey;
import io.github.malonetalk.model.po.MetricInfoPo;
import io.github.malonetalk.utils.MetricAliasUtils;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Deterministic matching; ranking never resolves two definitions of the same term. */
public final class MetricMatcher {
    // 分组前的命中位置也要有界，避免重复短语在排序前占满内存。
    private static final int MAX_PHRASE_HITS = 4096;

    private MetricMatcher() {}

    /** 按规范词合并各批次。只收录能命中或补全本次输入的词，不为每个指标另建词表。 */
    public static void collectTerms(
            Map<String, List<TermKey>> terms, List<MetricInfoPo> rows, String query) {
        collectTerms(Map.of(query, terms), rows);
    }

    /** 同一批名称和别名只归一化一次。各目标独立建索引，避免把其他目标的 key 当作句中短语。 */
    public static void collectTerms(
            Map<String, Map<String, List<TermKey>>> indexes, List<MetricInfoPo> rows) {
        for (var row : rows) {
            String key = row.getMetricKey();
            if (key == null || key.isBlank()) continue;
            collect(indexes, MetricAliasUtils.normalize(key), key, MatchField.KEY);
            String name = MetricAliasUtils.normalize(row.getName());
            collect(indexes, name, key, MatchField.NAME);
            MetricAliasUtils.shortName(name)
                    .ifPresent(term -> collect(indexes, term, key, MatchField.SHORT_NAME));
            MetricAliasUtils.forEachSearchAlias(
                    row.getAliases(), term -> collect(indexes, term, key, MatchField.ALIAS));
        }
    }

    private static void collect(
            Map<String, Map<String, List<TermKey>>> indexes,
            String term,
            String key,
            MatchField field) {
        if (term.isEmpty()) return;
        indexes.forEach(
                (query, terms) -> {
                    // 标识只允许整体匹配或补全，不能从一句话中截取 key 自动确认。
                    if (term.equals(query)
                            || field != MatchField.KEY
                                    && MetricAliasUtils.isPhrase(term)
                                    && query.contains(term)
                            || MetricSuggestions.mayComplete(term, field, query)) {
                        terms.computeIfAbsent(term, ignored -> new ArrayList<>())
                                .add(new TermKey(key, field));
                    }
                });
    }

    public static List<Hit> exact(Map<String, List<TermKey>> terms, String query) {
        var keys =
                terms.getOrDefault(query, List.of()).stream().map(TermKey::key).distinct().toList();
        return keys.isEmpty() ? List.of() : List.of(new Hit(0, query, keys));
    }

    /** 只在可读范围内按命中字段排序，同一指标多字段命中时保留最强的依据。 */
    public static List<TermKey> rankedKeys(List<TermKey> candidates, Set<String> readable) {
        var seen = new HashSet<String>();
        return candidates.stream()
                .filter(candidate -> readable.contains(candidate.key()))
                .sorted(Comparator.comparing(TermKey::field))
                .filter(candidate -> seen.add(candidate.key()))
                .toList();
    }

    /** 仅当没有可读的整句命中时扫描短语，保留位置供授权后消歧。 */
    public static List<Hit> phrases(Map<String, List<TermKey>> terms, String query) {
        List<Hit> hits = new ArrayList<>();
        for (var entry : terms.entrySet()) {
            String term = entry.getKey();
            if (!MetricAliasUtils.isPhrase(term) || term.length() >= query.length()) continue;
            var keys = entry.getValue().stream().map(TermKey::key).toList();
            for (int start = query.indexOf(term);
                    start >= 0;
                    start = query.indexOf(term, start + 1)) {
                int end = start + term.length();
                if (MetricAliasUtils.hasBoundaries(query, term, start, end)) {
                    if (hits.size() >= MAX_PHRASE_HITS)
                        throw BusinessErrorBuilder.forType(
                                        ErrorType.METRIC_CANDIDATE_LIMIT_EXCEEDED)
                                .toException();
                    hits.add(new Hit(start, term, keys));
                }
            }
        }
        // 同起点长词优先。权限回退只删除不可读的词，剩余命中的顺序不变。
        hits.sort(
                Comparator.comparingInt(Hit::start)
                        .thenComparing(Comparator.comparingInt(Hit::end).reversed()));
        return hits;
    }

    /** 只对授权后的完整目标分组；目标之间互不覆盖，同一个 key 只输出一次。 */
    public static Matches groupExact(Map<String, List<TermKey>> visible) {
        return groupOutermost(
                visible.keySet().stream()
                        .flatMap(query -> exact(visible, query).stream())
                        .toList());
    }

    /** 每个保留词独立判断歧义，不能用选择一个目标的方式消除另一个目标。 */
    public static Matches groupOutermost(List<Hit> retained) {
        var selected = new LinkedHashSet<String>();
        var groups = new LinkedHashSet<Group<String>>();
        int candidates = 0;
        for (var hit : retained) {
            var keys = hit.keys();
            if (keys.size() == 1) selected.add(keys.get(0));
            else if (!keys.isEmpty() && groups.add(new Group<>(hit.term(), keys, List.of()))) {
                candidates += keys.size();
                if (keys.size() > METRIC_GROUP_LIMIT || candidates > METRIC_CANDIDATE_LIMIT)
                    throw BusinessErrorBuilder.forType(ErrorType.METRIC_CANDIDATE_LIMIT_EXCEEDED)
                            .toException();
            }
        }
        if (selected.size() + groups.size() > METRIC_QUERY_LIMIT)
            throw BusinessErrorBuilder.forType(ErrorType.METRIC_SEARCH_LIMIT_EXCEEDED)
                    .toException();
        return new Matches(List.copyOf(selected), List.copyOf(groups));
    }

    /** 同一区间的 key 已合并。按起点升序、终点降序扫描，只保留终点超出已选区间的命中。 */
    public static List<Hit> outermost(List<Hit> ordered) {
        List<Hit> kept = new ArrayList<>();
        for (Hit hit : ordered) {
            if (kept.isEmpty() || hit.end() > kept.get(kept.size() - 1).end()) kept.add(hit);
        }
        return kept;
    }
}
