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

import io.github.malonetalk.model.bo.MetricLookupBo.Match;
import io.github.malonetalk.model.bo.MetricLookupBo.MatchField;
import io.github.malonetalk.model.bo.MetricLookupBo.TermKey;
import io.github.malonetalk.model.bo.MetricResolutionBo;
import io.github.malonetalk.utils.MetricAliasUtils;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** 补全只返回待核对的 key，不生成命中位置，不能参与消歧、写入已读版本或执行。 */
public final class MetricSuggestions {
    private static final int MIN_PREFIX = 3;

    private MetricSuggestions() {}

    /** 整体片段可补全所有字段。句中片段只收录前缀达到最小长度的正式名称。 */
    static boolean mayComplete(String term, MatchField field, String query) {
        if (!MetricAliasUtils.isPhrase(query)) return false;
        if (term.length() > query.length() && term.contains(query)) return true;
        if (field != MatchField.NAME || query.indexOf(term.charAt(0)) < 0) return false;
        return term.codePointCount(0, term.length()) > MIN_PREFIX
                && query.contains(term.substring(0, term.offsetByCodePoints(0, MIN_PREFIX)));
    }

    private record Completion(
            String key, int coverage, int position, int length, boolean officialName) {}

    /** 优先覆盖更多字符，再按片段位置、补全长度和字段排序。授权之后才能限制数量。 */
    public static List<String> suggest(
            Map<String, List<TermKey>> terms, String query, List<MetricResolutionBo> resolved) {
        if (!MetricAliasUtils.isPhrase(query)) return List.of();
        var selected =
                resolved.stream().map(r -> r.root().getMetricKey()).collect(Collectors.toSet());
        var matched = resolved.stream().flatMap(r -> r.match().stream()).map(Match::term).toList();
        var completions = new ArrayList<Completion>();
        for (var entry : terms.entrySet()) {
            String term = entry.getKey();
            int position = term.indexOf(query);
            boolean whole = position >= 0 && term.length() > query.length();
            String fragment = whole ? query : prefixInQuestion(term, query);
            // 多指标问题可以同时补全遗漏目标和更具体的限定，但不推荐已被命中词完整覆盖的片段。
            if (fragment.isEmpty() || matched.stream().anyMatch(m -> m.contains(fragment)))
                continue;
            int coverage = fragment.codePointCount(0, fragment.length());
            for (var candidate : entry.getValue()) {
                boolean official = candidate.field() == MatchField.NAME;
                if (!official && (!whole || !selected.isEmpty())) continue;
                if (selected.contains(candidate.key())) continue;
                completions.add(
                        new Completion(
                                candidate.key(),
                                coverage,
                                Math.max(0, position),
                                term.length(),
                                official));
            }
        }
        return completions.stream()
                .sorted(
                        Comparator.comparingInt(Completion::coverage)
                                .reversed()
                                .thenComparingInt(Completion::position)
                                .thenComparingInt(Completion::length)
                                .thenComparing(Completion::officialName, Comparator.reverseOrder()))
                .map(Completion::key)
                .distinct()
                .toList();
    }

    /** 只推荐至少连续出现三个字符的正式名称前缀，不从英文标识符内部截词。 */
    private static String prefixInQuestion(String term, String query) {
        String longest = "";
        int first = term.codePointAt(0);
        for (int start = query.indexOf(first);
                start >= 0;
                start = query.indexOf(first, start + 1)) {
            int length = 0;
            while (length < term.length()
                    && start + length < query.length()
                    && term.codePointAt(length) == query.codePointAt(start + length)) {
                length += Character.charCount(term.codePointAt(length));
            }
            if (length == term.length()) return "";
            if (length < MIN_PREFIX || length <= longest.length()) continue;
            String prefix = term.substring(0, length).stripTrailing();
            if (prefix.length() > longest.length()
                    && prefix.codePointCount(0, prefix.length()) >= MIN_PREFIX
                    && MetricAliasUtils.hasBoundaries(
                            query, prefix, start, start + prefix.length())) {
                longest = prefix;
            }
        }
        return longest;
    }
}
