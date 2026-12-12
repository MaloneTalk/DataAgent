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

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.model.bo.ChartPayloadBo;
import io.github.malonetalk.model.bo.QuerySnapshotBo;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
@RequiredArgsConstructor
public class ReportContentConverter {
    private final ObjectMapper objectMapper;
    private final ChartConverter charts;

    public String chart(ChartPayloadBo chart) {
        try {
            return "\n\n### "
                    + text(chart.spec().title())
                    + "\n\n"
                    + fence(
                            "data-agent-chart",
                            objectMapper.writeValueAsString(charts.toMetadata(chart)))
                    + "\n> 图表结果："
                    + text(chart.resultId())
                    + "；来源结果："
                    + text(chart.sourceResultId())
                    + "\n\n";
        } catch (JsonProcessingException e) {
            throw BusinessException.of(
                    ErrorCode.OPERATION_FAILED, "Failed to serialize report chart.", e);
        }
    }

    public String table(QuerySnapshotBo snapshot) {
        var result = snapshot.result();
        if (result.rows().size() > 200) {
            throw BusinessException.of(
                    ErrorCode.BAD_REQUEST,
                    "Report tables support at most 200 rows. Aggregate the result in Python or"
                            + " export the complete data to a file.");
        }
        StringBuilder table = new StringBuilder("\n\n");
        if (result.rows().isEmpty()) {
            table.append("（无数据）\n");
        } else {
            table.append(row(result.columns()))
                    .append(row(result.columns().stream().map(column -> "---").toList()));
            for (var values : result.rows()) {
                table.append(row(result.columns().stream().map(values::get).toList()));
            }
        }
        return table.append("\n> 来源结果：")
                .append(text(snapshot.resultId()))
                .append("\n\n")
                .toString();
    }

    public String provenance(QuerySnapshotBo snapshot) {
        var source = snapshot.source();
        StringBuilder result =
                new StringBuilder("\n### 结果 ").append(text(snapshot.resultId())).append("\n\n");
        result.append("- 数据源：")
                .append(text(source.datasourceName()))
                .append("（ID：")
                .append(source.datasourceId())
                .append("）；数据库：")
                .append(text(source.databaseName()))
                .append("\n")
                .append("- 数据时间（查询快照）：")
                .append(text(Optional.ofNullable(snapshot.queriedAt()).orElse("未知（历史结果未记录）")))
                .append("\n")
                .append("- 返回行数：")
                .append(snapshot.result().rows().size())
                .append("；是否截断：")
                .append(snapshot.result().truncated() ? "是" : "否")
                .append("\n")
                .append("- 筛选条件与原始查询：\n\n")
                .append(fence("sql", snapshot.originalSql()))
                .append("\n- 实际执行查询：\n\n")
                .append(fence("sql", source.executedSql()));
        if (StringUtils.hasText(snapshot.sourceResultId())) {
            result.append("\n- Python 来源结果：")
                    .append(text(snapshot.sourceResultId()))
                    .append("\n")
                    .append("\n")
                    .append(fence("python", snapshot.code()));
        }
        return result.toString();
    }

    private String row(List<?> values) {
        return values.stream().map(this::text).collect(Collectors.joining(" | ", "| ", " |\n"));
    }

    private String text(Object value) {
        return Objects.toString(value, "")
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\\", "\\\\")
                .replace("|", "\\|")
                .replace("`", "\\`")
                .replace("*", "\\*")
                .replace("_", "\\_")
                .replace("[", "\\[")
                .replace("]", "\\]")
                .replace("\r", " ")
                .replace("\n", " ");
    }

    private String fence(String language, String content) {
        String value = Objects.toString(content, "");
        int length =
                Pattern.compile("`+")
                        .matcher(value)
                        .results()
                        .mapToInt(match -> match.group().length())
                        .max()
                        .orElse(0);
        String delimiter = "`".repeat(Math.max(3, length + 1));
        return delimiter + language + "\n" + value + "\n" + delimiter + "\n";
    }
}
