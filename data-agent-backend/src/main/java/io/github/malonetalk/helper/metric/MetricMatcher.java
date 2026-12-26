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

import io.github.malonetalk.model.bo.MetricLookupBo.Group;
import io.github.malonetalk.model.bo.MetricSearchIndexBo;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** Deterministic matching; ranking never resolves two definitions of the same term. */
public final class MetricMatcher {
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

    /** 同一段重叠命中只选一个指标。分离的歧义逐组确认，独立命中留到最终结果。 */
    public static Matches rank(List<Hit> hits) {
        var retained = outermost(hits);
        var independent = new LinkedHashSet<String>();
        var conflicts = new LinkedHashSet<Group<String>>();
        for (int start = 0; start < retained.size(); ) {
            int end = start + 1;
            // 去掉包含关系后终点单调，和前一项相交即属于同一组。
            while (end < retained.size() && retained.get(end).start() < retained.get(end - 1).end())
                end++;
            var group =
                    retained.subList(start, end).stream()
                            .sorted(Comparator.comparingInt(Hit::length).reversed())
                            .flatMap(hit -> hit.keys().stream())
                            .distinct()
                            .toList();
            if (group.size() == 1) independent.add(group.get(0));
            else {
                // 只合并同词的重复提及，不能仅凭候选相同跳过另一处选择。
                var terms =
                        retained.subList(start, end).stream().map(Hit::term).distinct().toList();
                conflicts.add(new Group<>(String.join(" / ", terms), group));
            }
            start = end;
        }
        return new Matches(List.copyOf(independent), List.copyOf(conflicts));
    }

    /** 起点递增、同起点长词在前。只需比较最远终点，同一区间的不同指标都要保留。 */
    private static List<Hit> outermost(List<Hit> hits) {
        var ordered =
                hits.stream()
                        .sorted(
                                Comparator.comparingInt(Hit::start)
                                        .thenComparing(
                                                Comparator.comparingInt(Hit::end).reversed()))
                        .toList();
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

    public record Matches(List<String> candidates, List<Group<String>> conflicts) {}

    public record Hit(int start, String term, List<String> keys) {
        int end() {
            return start + length();
        }

        int length() {
            return term.length();
        }
    }
}
