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
package io.github.malonetalk.model.converter;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.QueryResult;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** SQL 允许有限预览；Python 仅在能完整展示时返回正文，超限交由调用方导出快照。 */
@Component
@RequiredArgsConstructor
public class ResultPreviewConverter {
    private static final int MAX_ROWS = 100;
    private static final int MAX_CHARS = 16_000;
    private final ObjectMapper objectMapper;

    /** SQL 最多预览前 100 行，可缩短长单元格；列统计仍覆盖全部已保存行。 */
    public String format(QueryResult result) {
        StringBuilder text =
                summary(result)
                        .append("\nPreview: at most ")
                        .append(MAX_ROWS)
                        .append(" rows; statistics cover stored rows only.\n");
        if (!appendStatistics(text, result)) return bounded(text);
        for (var row : result.rows().stream().limit(MAX_ROWS).toList()) {
            appendJson(text, previewRow(row));
            if (text.length() > MAX_CHARS) return bounded(text);
        }
        return text.toString();
    }

    /** Python 结果须在 100 行和 16000 字符内完整展示原值；任一超限均不返回部分数据。 */
    public Optional<String> formatComplete(QueryResult result) {
        if (result.truncated()
                || result.rows().size() != result.totalRows()
                || result.rows().size() > MAX_ROWS) return Optional.empty();
        StringBuilder text =
                summary(result)
                        .append("\nComplete result: all stored rows and original cell values.\n");
        if (!appendStatistics(text, result)) return Optional.empty();
        for (var row : result.rows()) {
            appendJson(text, row);
            if (text.length() > MAX_CHARS) return Optional.empty();
        }
        return Optional.of(text.toString());
    }

    private StringBuilder summary(QueryResult result) {
        StringBuilder text = new StringBuilder("Stored rows: ").append(result.totalRows());
        return text.append("\nTotal query rows: ")
                .append(
                        result.truncated()
                                ? "unknown (snapshot limit reached)"
                                : result.totalRows())
                .append("\nSnapshot truncated: ")
                .append(result.truncated());
    }

    private boolean appendStatistics(StringBuilder text, QueryResult result) {
        text.append("Columns:\n");
        for (String column : result.columns()) {
            appendJson(text, columnStatistics(result, column));
            if (text.length() > MAX_CHARS) return false;
        }
        text.append("Rows:\n");
        return text.length() <= MAX_CHARS;
    }

    private void appendJson(StringBuilder text, Map<String, Object> value) {
        try {
            text.append(objectMapper.writeValueAsString(value)).append('\n');
        } catch (JsonProcessingException exception) {
            throw BusinessErrorBuilder.forType(ErrorType.OPERATION_FAILED)
                    .message("Failed to format result preview.")
                    .cause(exception)
                    .toException();
        }
    }

    /** 统计完整快照，而不是已经被截断为展示行数的预览。 */
    private Map<String, Object> columnStatistics(QueryResult result, String column) {
        int nulls = 0;
        String type = "unknown";
        BigDecimal min = null;
        BigDecimal max = null;
        for (var row : result.rows()) {
            Object value = row.get(column);
            if (value == null) {
                nulls++;
            } else {
                type =
                        value instanceof Number
                                ? "number"
                                : value instanceof Boolean ? "boolean" : "string";
                if (value instanceof Number) {
                    try {
                        BigDecimal number = new BigDecimal(value.toString());
                        min = min == null ? number : min.min(number);
                        max = max == null ? number : max.max(number);
                    } catch (NumberFormatException ignored) {
                        // Nonfinite database values are not numeric statistics.
                    }
                }
            }
        }
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("name", column);
        stats.put("type", type);
        stats.put("null_count", nulls);
        if (min != null) {
            stats.put("min", min);
            stats.put("max", max);
        }
        return stats;
    }

    private Map<String, Object> previewRow(Map<String, Object> row) {
        Map<String, Object> preview = new LinkedHashMap<>();
        row.forEach(
                (key, value) ->
                        preview.put(
                                key,
                                value instanceof String string && string.length() > 256
                                        ? string.substring(0, 256) + "…"
                                        : value));
        return preview;
    }

    private String bounded(StringBuilder text) {
        String notice =
                "\n"
                        + "预览文本达到字符上限，Result ID 仍包含全部已保存行。Snapshot truncated=false 时可通过"
                        + " execute_python 分析或 export_table 导出完整快照；若为 true，需先调整 SQL 聚合或筛选再查询。";
        return text.substring(0, MAX_CHARS - notice.length()) + notice;
    }
}
