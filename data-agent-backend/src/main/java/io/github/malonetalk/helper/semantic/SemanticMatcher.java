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
package io.github.malonetalk.helper.semantic;

import io.github.malonetalk.model.bo.ColumnPromptResponse;
import io.github.malonetalk.model.bo.SemanticSearchBo;
import io.github.malonetalk.model.bo.SemanticSearchBo.ColumnMatch;
import io.github.malonetalk.model.bo.SemanticSearchBo.Keyword;
import io.github.malonetalk.model.bo.SemanticSearchBo.Match;
import io.github.malonetalk.model.po.TableInfo;
import io.github.malonetalk.utils.MetricAliasUtils;
import io.github.malonetalk.utils.SemanticUtils;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** 仅用可见文本排序，整词强于中文相邻双字。每个词只取最强命中，宽表不会因相似列多而重复加分。 */
public final class SemanticMatcher {
    private static final Comparator<ColumnMatch> COLUMN_ORDER =
            Comparator.comparingInt(ColumnMatch::score)
                    .reversed()
                    .thenComparing(m -> m.column().name());
    private static final int MAX_COLUMNS = 6;

    private SemanticMatcher() {}

    public static List<ColumnMatch> columns(
            SemanticSearchBo query, List<ColumnPromptResponse> columns) {
        return columns.stream()
                .map(c -> new ColumnMatch(c, score(query, c)))
                .filter(c -> c.score() > 0)
                .sorted(COLUMN_ORDER)
                .toList();
    }

    public static Match table(
            SemanticSearchBo query,
            TableInfo table,
            List<ColumnPromptResponse> columns,
            String domainDescription) {
        var name = MetricAliasUtils.normalize(table.getTableName());
        var description = MetricAliasUtils.normalize(table.getTableDescription());
        var grain = MetricAliasUtils.normalize(table.getDataGranularity());
        var domain = MetricAliasUtils.normalize(SemanticUtils.normalizeDomain(table.getDomain()));
        var domainLabel = MetricAliasUtils.normalize(domainDescription);
        var bestColumns = new int[query.terms().size()];
        var matches = new ArrayList<ColumnMatch>();
        for (var column : columns) {
            int score = columnScore(query, column, bestColumns);
            if (score > 0) matches.add(new ColumnMatch(column, score));
        }
        int score = 0;
        for (int i = 0; i < bestColumns.length; ++i) {
            Keyword term = query.terms().get(i);
            int best = bestColumns[i];
            best = Math.max(best, 6 * strength(name, term));
            best = Math.max(best, 5 * strength(description, term));
            best = Math.max(best, 4 * strength(grain, term));
            best = Math.max(best, 2 * strength(domain, term));
            best = Math.max(best, 2 * strength(domainLabel, term));
            score += best;
        }
        var names =
                matches.stream()
                        .sorted(COLUMN_ORDER)
                        .limit(MAX_COLUMNS)
                        .map(m -> m.column().name())
                        .toList();
        return new Match(score, names);
    }

    private static int score(SemanticSearchBo query, ColumnPromptResponse column) {
        return columnScore(query, column, new int[query.terms().size()]);
    }

    private static int columnScore(
            SemanticSearchBo query, ColumnPromptResponse column, int[] best) {
        String name = MetricAliasUtils.normalize(column.name());
        String label = MetricAliasUtils.normalize(column.description());
        int score = 0;
        for (int i = 0; i < best.length; ++i) {
            Keyword term = query.terms().get(i);
            int value = Math.max(6 * strength(name, term), 5 * strength(label, term));
            best[i] = Math.max(best[i], value);
            score += value;
        }
        return score;
    }

    private static int strength(String text, Keyword keyword) {
        if (text.isEmpty()) return 0;
        var term = keyword.text();
        if (text.equals(term)) return 6;
        if (text.contains(term)) return 4;
        // 中文没有空格分隔时允许弱匹配。单字不从原句任意截取。
        if (keyword.pairs().isEmpty()) return 0;
        if (MetricAliasUtils.isPhrase(text) && term.contains(text)) return 3;
        int hits = 0;
        for (String pair : keyword.pairs()) {
            if (text.contains(pair) && ++hits == 2) return 2;
        }
        return hits;
    }
}
