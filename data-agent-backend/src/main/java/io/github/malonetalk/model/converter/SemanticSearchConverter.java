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
package io.github.malonetalk.model.converter;

import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.ColumnPromptResponse;
import io.github.malonetalk.model.bo.JoinPathResultBo;
import io.github.malonetalk.model.bo.SemanticSearchBo;
import io.github.malonetalk.model.bo.SemanticSearchBo.ColumnMatch;
import io.github.malonetalk.model.bo.SemanticSearchBo.Keyword;
import io.github.malonetalk.model.bo.SemanticSearchBo.Schema;
import io.github.malonetalk.model.bo.TablePromptResponse;
import io.github.malonetalk.model.bo.ToolResultBo;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.utils.JsonUtils;
import io.github.malonetalk.utils.MetricAliasUtils;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 将检索参数、已授权命中和路径转换为工具输出。无检索词时沿用完整目录和表结构。 */
@Component
@RequiredArgsConstructor
public class SemanticSearchConverter {
    private static final Pattern WORDS = Pattern.compile("[\\p{L}\\p{N}_]+");
    private static final Pattern HAN = Pattern.compile("\\p{IsHan}{3,}");
    private final JsonUtils json;

    public Optional<SemanticSearchBo> query(
            Optional<String> hint, Optional<Integer> limit, boolean schema) {
        int topK = limit.orElse(schema ? 12 : 5);
        int maximum = schema ? 50 : 20;
        if (topK <= 0 || topK > maximum || limit.isPresent() && hint.isEmpty()) {
            throw BusinessErrorBuilder.forType(ErrorType.TOOL_PARAMETER_INVALID)
                    .format("top_k")
                    .message("top_k 仅用于关键词检索，范围 1 至 " + maximum)
                    .toException();
        }
        return hint.map(
                text -> {
                    if (text.length() > 256) throw invalidHint();
                    var normalized = MetricAliasUtils.normalize(text);
                    var terms =
                            WORDS.matcher(normalized)
                                    .results()
                                    .map(r -> r.group())
                                    .distinct()
                                    .limit(33)
                                    .toList();
                    if (terms.isEmpty() || terms.size() > 32) throw invalidHint();
                    return new SemanticSearchBo(terms.stream().map(this::keyword).toList(), topK);
                });
    }

    /** 每个中文检索词只拆分一次，避免遍历宽表时按字段反复创建相同片段。 */
    private Keyword keyword(String term) {
        if (!HAN.matcher(term).matches()) return new Keyword(term, List.of());
        int[] points = term.codePoints().toArray();
        var pairs =
                IntStream.range(0, points.length - 1)
                        .mapToObj(i -> new String(points, i, 2))
                        .distinct()
                        .toList();
        return new Keyword(term, pairs);
    }

    private RuntimeException invalidHint() {
        return BusinessErrorBuilder.forType(ErrorType.TOOL_PARAMETER_INVALID)
                .format("hint")
                .message("hint 最多 256 个字符，须包含 1 至 32 个不同关键词")
                .toException();
    }

    public ToolResultBo catalog(DatasourcePo datasource, List<TablePromptResponse> tables) {
        return new ToolResultBo(json.toJson(tables), metadata(datasource));
    }

    public ToolResultBo ranked(
            DatasourcePo datasource, List<TablePromptResponse> items, int total) {
        var result = metadata(datasource);
        boolean truncated = total > items.size();
        result.put("items", items);
        result.put("matchedCount", total);
        result.put("truncated", truncated);
        return new ToolResultBo(
                json.toJson(Map.of("items", items, "truncated", truncated)), result);
    }

    public ToolResultBo schema(
            DatasourcePo datasource,
            String table,
            Schema schema,
            Optional<JoinPathResultBo> plans,
            Optional<List<ColumnMatch>> matches,
            int topK) {
        var result = metadata(datasource);
        var columns = schema.columns();
        var header = new StringBuilder();
        result.put("businessKeyColumns", schema.businessKeyColumns());
        if (!schema.businessKeyColumns().isEmpty())
            header.append("业务唯一键（声明） ")
                    .append(json.toJson(schema.businessKeyColumns()))
                    .append("\n");
        if (!schema.relations().isEmpty()) {
            result.put("relations", schema.relations());
            header.append("出向关系 ").append(json.toJson(schema.relations())).append("\n");
        }
        if (matches.isPresent()) {
            var hits = matches.get();
            var names = hits.stream().limit(topK).map(m -> m.column().name()).toList();
            result.put("matchedColumns", names);
            result.put("matchedCount", hits.size());
            result.put("columnsTruncated", hits.size() > topK);
            var selected = new LinkedHashSet<>(names);
            selected.addAll(schema.businessKeyColumns());
            // 验证关联时不受相关性排序截断，只补充当前可读、可见的主键与主表连接键。
            columns.stream()
                    .filter(c -> Boolean.TRUE.equals(c.primaryKey()))
                    .forEach(c -> selected.add(c.name()));
            plans.stream()
                    .flatMap(p -> p.candidates().stream())
                    .flatMap(candidate -> candidate.joins().stream())
                    .filter(step -> step.fromTable().equalsIgnoreCase(table))
                    .flatMap(step -> step.columnPairs().stream())
                    .forEach(pair -> selected.add(pair.from()));
            var byName = new TreeMap<String, ColumnPromptResponse>(String.CASE_INSENSITIVE_ORDER);
            columns.forEach(c -> byName.put(c.name(), c));
            columns =
                    selected.stream().map(byName::get).filter(Objects::nonNull).distinct().toList();
            header.append("匹配 ").append(names.size()).append(" 列，另保留必要键");
            if (hits.size() > topK) header.append("，还有更多匹配");
            header.append("\n");
        }
        header.append(TableSchemaConverter.formatTableSchema(table, columns));
        plans.ifPresent(p -> header.append("\nJOIN plans:\n").append(json.toJson(p)));
        return new ToolResultBo(header.toString(), result);
    }

    private Map<String, Object> metadata(DatasourcePo datasource) {
        var result = new LinkedHashMap<String, Object>();
        result.put("datasourceId", datasource.getId());
        result.put("datasourceName", datasource.getName());
        return result;
    }
}
