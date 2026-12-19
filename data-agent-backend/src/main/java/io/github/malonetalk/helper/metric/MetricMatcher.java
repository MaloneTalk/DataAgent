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

import io.github.malonetalk.model.bo.MetricInfoBo;
import io.github.malonetalk.utils.MetricAliasUtils;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/** Deterministic matching; ranking never resolves two definitions of the same term. */
public final class MetricMatcher {
    private MetricMatcher() {}

    /** 单次扫描保留位置，授权后再决定整句优先、长词覆盖和歧义。 */
    public static List<Hit> hits(List<MetricInfoBo> metrics, String hint) {
        String query = MetricAliasUtils.normalize(hint);
        List<Hit> hits = new ArrayList<>();
        for (MetricInfoBo metric : metrics) {
            for (String term : terms(metric)) {
                if (term.equals(query)) {
                    hits.add(new Hit(metric, 0, query.length(), true));
                } else if (term.length() >= 2) {
                    for (int start = query.indexOf(term);
                            start >= 0;
                            start = query.indexOf(term, start + 1)) {
                        int end = start + term.length();
                        if (hasBoundaries(query, term, start, end))
                            hits.add(new Hit(metric, start, end, false));
                    }
                }
            }
        }
        return hits;
    }

    /** 只对可读命中排序。等长候选保留原始目录顺序，避免改变澄清选项编号。 */
    public static Matches rank(List<Hit> hits) {
        var exact = hits.stream().filter(Hit::exact).toList();
        var retained = exact.isEmpty() ? outermost(hits) : exact;
        var conflict = firstConflict(retained);
        var keep = Set.copyOf(retained);
        var candidates =
                hits.stream()
                        .filter(keep::contains)
                        .filter(hit -> conflict.isEmpty() || overlaps(hit, conflict.get()))
                        .sorted(Comparator.comparingInt(Hit::length).reversed())
                        .map(Hit::metric)
                        .distinct()
                        .toList();
        return new Matches(candidates, conflict.isPresent());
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

    /** 去掉被包含的区间后起点与终点均单调。倒序维护右侧最近的不同指标，找到最早的冲突。 */
    private static Optional<Hit> firstConflict(List<Hit> ordered) {
        int next = ordered.size();
        int first = -1;
        for (int i = ordered.size() - 2; i >= 0; i--) {
            var hit = ordered.get(i);
            if (!hit.metric().equals(ordered.get(i + 1).metric())) next = i + 1;
            if (next < ordered.size() && overlaps(hit, ordered.get(next))) first = i;
        }
        return first < 0 ? Optional.empty() : Optional.of(ordered.get(first));
    }

    private static boolean overlaps(Hit left, Hit right) {
        return left.start() < right.end() && right.start() < left.end();
    }

    private static List<String> terms(MetricInfoBo metric) {
        return Stream.concat(
                        Stream.of(metric.getName()),
                        MetricAliasUtils.aliases(metric.getAliases()).stream())
                .map(MetricAliasUtils::normalize)
                .filter(term -> !term.isEmpty())
                .distinct()
                .toList();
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

    public record Matches(List<MetricInfoBo> candidates, boolean conflicting) {}

    public record Hit(MetricInfoBo metric, int start, int end, boolean exact) {
        int length() {
            return end - start;
        }
    }
}
