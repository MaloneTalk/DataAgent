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
import io.github.malonetalk.model.bo.MetricLookupBo.Matches;
import io.github.malonetalk.model.bo.MetricSearchIndexBo;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** Deterministic matching; ranking never resolves two definitions of the same term. */
public final class MetricMatcher {
    private static final Comparator<Hit> LONGEST_FIRST =
            Comparator.comparingInt((Hit hit) -> hit.term().length()).reversed();

    private MetricMatcher() {}

    public static List<Hit> exact(MetricSearchIndexBo index, String query) {
        var keys =
                Stream.concat(
                                index.keys().getOrDefault(query, List.of()).stream(),
                                index.terms().getOrDefault(query, List.of()).stream())
                        .distinct()
                        .toList();
        return keys.isEmpty() ? List.of() : List.of(new Hit(0, query, keys));
    }

    /** 仅当没有可读的整句命中时扫描短语，保留位置供授权后消歧。 */
    public static List<Hit> phrases(MetricSearchIndexBo index, String query) {
        List<Hit> hits = new ArrayList<>();
        for (var entry : index.terms().entrySet()) {
            String term = entry.getKey();
            if (term.length() < 2 || term.length() >= query.length()) continue;
            for (int start = query.indexOf(term);
                    start >= 0;
                    start = query.indexOf(term, start + 1)) {
                int end = start + term.length();
                if (hasBoundaries(query, term, start, end)) {
                    // 同一词的所有位置共享索引中的 key 列表，避免按位置和候选数做笛卡尔积。
                    hits.add(new Hit(start, term, entry.getValue()));
                }
            }
        }
        // 同起点长词优先。权限回退只删除不可读的词，剩余命中的顺序不变。
        hits.sort(
                Comparator.comparingInt(Hit::start)
                        .thenComparing(Comparator.comparingInt(Hit::end).reversed()));
        return hits;
    }

    /** 部分词只用于推荐，优先前缀和较短的补全。权限校验后再截断。 */
    public static List<String> suggestions(MetricSearchIndexBo index, String query) {
        if (query.length() < 2) return List.of();
        return Stream.concat(index.terms().entrySet().stream(), index.keys().entrySet().stream())
                .filter(e -> e.getKey().length() > query.length() && e.getKey().contains(query))
                .sorted(
                        Map.Entry.comparingByKey(
                                Comparator.comparingInt((String term) -> term.indexOf(query))
                                        .thenComparingInt(String::length)))
                .flatMap(e -> e.getValue().stream())
                .distinct()
                .toList();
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

    /** 输入沿用 exact 或 phrases 的位置顺序，只比较最远终点，保留同一区间的不同指标。 */
    public static List<Hit> outermost(List<Hit> ordered) {
        List<Hit> kept = new ArrayList<>();
        for (Hit hit : ordered) {
            if (!kept.isEmpty()) {
                var last = kept.get(kept.size() - 1);
                if (hit.end() < last.end() || hit.end() == last.end() && hit.start() > last.start())
                    continue;
            }
            kept.add(hit);
        }
        return kept;
    }

    private static boolean hasBoundaries(String query, String term, int start, int end) {
        return (!isIdentifier(term.charAt(0))
                        || start == 0
                        || !isIdentifier(query.charAt(start - 1)))
                && (!isIdentifier(term.charAt(term.length() - 1))
                        || end == query.length()
                        || !isIdentifier(query.charAt(end)));
    }

    private static boolean isIdentifier(char value) {
        return value >= 'a' && value <= 'z' || value >= '0' && value <= '9' || value == '_';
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

    /** 选定词只排除与它直接相交的词。一个 key 匹配多个词时沿用候选展示顺序。 */
    public static Matches remaining(List<Hit> hits, String key) {
        var chosen =
                hits.stream().filter(h -> h.keys().contains(key)).min(LONGEST_FIRST).orElseThrow();
        return groupOutermost(
                hits.stream()
                        .filter(h -> h.end() <= chosen.start() || h.start() >= chosen.end())
                        .toList());
    }
}
