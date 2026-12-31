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
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/** Deterministic matching; ranking never resolves two definitions of the same term. */
public final class MetricMatcher {
    // 分组前的命中位置也要有界，避免重复短语在排序前占满内存。
    private static final int MAX_PHRASE_HITS = 4096;
    private static final Comparator<Hit> LONGEST_FIRST =
            Comparator.comparingInt((Hit hit) -> hit.term().length()).reversed();

    private MetricMatcher() {}

    /** 按规范词合并各批次。只收录能命中或补全本次输入的词，不为每个指标另建词表。 */
    public static void collectTerms(
            Map<String, List<TermKey>> terms, List<MetricInfoPo> rows, String query) {
        for (var row : rows) {
            String key = row.getMetricKey();
            if (key == null || key.isBlank()) continue;
            collect(terms, query, MetricAliasUtils.normalize(key), key, MatchField.KEY);
            String name = MetricAliasUtils.normalize(row.getName());
            collect(terms, query, name, key, MatchField.NAME);
            MetricAliasUtils.shortName(name)
                    .ifPresent(term -> collect(terms, query, term, key, MatchField.SHORT_NAME));
            MetricAliasUtils.forEachSearchAlias(
                    row.getAliases(), term -> collect(terms, query, term, key, MatchField.ALIAS));
        }
    }

    private static void collect(
            Map<String, List<TermKey>> terms,
            String query,
            String term,
            String key,
            MatchField field) {
        if (term.isEmpty()) return;
        // 标识只允许整体匹配或补全，不能从一句话中截取 key 自动确认。
        if (term.equals(query)
                || field != MatchField.KEY
                        && MetricAliasUtils.isPhrase(term)
                        && query.contains(term)
                || MetricSuggestions.mayComplete(term, field, query)) {
            terms.computeIfAbsent(term, ignored -> new ArrayList<>()).add(new TermKey(key, field));
        }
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

    /** 同一词的所有位置共用一份已授权、按字段排序的 key，重复出现时不重复展开候选。 */
    public static Matches groupVisible(List<Hit> hits, Map<String, List<TermKey>> visibleTerms) {
        var keys = new HashMap<String, List<String>>();
        visibleTerms.forEach(
                (term, values) -> keys.put(term, values.stream().map(TermKey::key).toList()));
        return groupOutermost(
                hits.stream().map(h -> new Hit(h.start(), h.term(), keys.get(h.term()))).toList());
    }

    /** 按位置对可读命中分组，链式交叉中的首尾词可能同时成立。 */
    public static Matches groupOutermost(List<Hit> retained) {
        var independent = new LinkedHashSet<String>();
        var conflicts = new LinkedHashSet<Group<String>>();
        for (int start = 0; start < retained.size(); ) {
            int end = start + 1;
            // 去掉包含关系后终点单调，和前一项相交即属于同一组。
            while (end < retained.size() && retained.get(end).start() < retained.get(end - 1).end())
                end++;
            var hits = retained.subList(start, end);
            var group =
                    hits.stream()
                            .sorted(LONGEST_FIRST)
                            .flatMap(hit -> hit.keys().stream())
                            .distinct()
                            .toList();
            if (group.size() == 1) independent.add(group.get(0));
            else {
                var terms = hits.stream().map(Hit::term).distinct().toList();
                conflicts.add(new Group<>(String.join(" / ", terms), group, overlaps(hits)));
            }
            start = end;
        }
        var matches = new Matches(List.copyOf(independent), List.copyOf(conflicts));
        checkLimits(matches);
        return matches;
    }

    /** 首尾相交时整组互斥。其余只保留相对位置，同一组词重复出现也只需确认一次。 */
    private static List<Hit> overlaps(List<Hit> hits) {
        var first = hits.get(0);
        if (hits.get(hits.size() - 1).start() < first.end()) return List.of();
        return hits.stream()
                .map(hit -> new Hit(hit.start() - first.start(), hit.term(), hit.keys()))
                .toList();
    }

    /** 同一区间的 key 已合并。按起点升序、终点降序扫描，只保留终点超出已选区间的命中。 */
    public static List<Hit> outermost(List<Hit> ordered) {
        List<Hit> kept = new ArrayList<>();
        for (Hit hit : ordered) {
            if (kept.isEmpty() || hit.end() > kept.get(kept.size() - 1).end()) kept.add(hit);
        }
        return kept;
    }

    /** 去掉包含关系后终点递增。贪心选最早结束的区间，预留链式交叉最多能产生的指标数。 */
    private static void checkLimits(Matches matches) {
        int outputs = matches.candidates().size();
        int count = 0;
        for (var group : matches.conflicts()) {
            if (group.overlaps().isEmpty()) {
                outputs++;
                count += group.candidates().size();
            } else {
                int end = 0;
                for (var hit : group.overlaps()) {
                    count += hit.keys().size();
                    if (hit.start() >= end) {
                        outputs++;
                        end = hit.end();
                    }
                }
            }
            if (group.candidates().size() > METRIC_GROUP_LIMIT || count > METRIC_CANDIDATE_LIMIT)
                throw BusinessErrorBuilder.forType(ErrorType.METRIC_CANDIDATE_LIMIT_EXCEEDED)
                        .toException();
        }
        if (outputs > METRIC_QUERY_LIMIT)
            throw BusinessErrorBuilder.forType(ErrorType.METRIC_SEARCH_LIMIT_EXCEEDED)
                    .toException();
    }

    /** 选定的 key 可能对应多个位置。逐一排除与该位置相交的短语，交给调用方比较最终选择。 */
    public static Stream<Matches> remaining(List<Hit> hits, String key) {
        if (hits.isEmpty()) return Stream.of(new Matches(List.of(), List.of()));
        return hits.stream()
                .filter(hit -> hit.keys().contains(key))
                .map(chosen -> groupOutermost(hits.stream().filter(chosen::disjoint).toList()));
    }
}
