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
package io.github.malonetalk.service.asset.impl;

import io.agentscope.core.message.Msg;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.QuerySnapshotBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.converter.ReportContentConverter;
import io.github.malonetalk.service.asset.ChartService;
import io.github.malonetalk.service.asset.QueryResultService;
import io.github.malonetalk.service.asset.ReportContentService;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/** Resolves report references through the same permission checks used by Python and charts. */
@Service
@RequiredArgsConstructor
public class ReportContentServiceImpl implements ReportContentService {
    private static final Pattern REFERENCE = Pattern.compile("\\{\\{(chart|result):([^{}\\s]+)}}");
    private static final Pattern RAW_CHART =
            Pattern.compile("(?i)(?:`{3,}|~{3,})\\s*(?:echarts|json|data-agent-chart)\\b");
    private final ChartService charts;
    private final QueryResultService results;
    private final ReportContentConverter converter;

    @Override
    public String resolve(String markdown, List<Msg> messages, ToolCallContext context) {
        if (!StringUtils.hasText(markdown) || RAW_CHART.matcher(markdown).find()) {
            throw invalid(
                    "Use {{chart:Result ID}} or {{result:Result ID}}; raw chart configurations are"
                            + " not allowed.");
        }
        String withoutReferences = REFERENCE.matcher(markdown).replaceAll("");
        if (withoutReferences.contains("{{chart:") || withoutReferences.contains("{{result:")) {
            throw invalid("Report contains a malformed result reference.");
        }
        Matcher matcher = REFERENCE.matcher(markdown);
        Map<String, QuerySnapshotBo> sourceMetadata = new LinkedHashMap<>();
        Map<String, String> renderedTables = new LinkedHashMap<>();
        StringBuilder content = new StringBuilder();
        while (matcher.find()) {
            String resultId = matcher.group(2);
            String replacement;
            if ("chart".equals(matcher.group(1))) {
                var chart = charts.resolve(resultId, messages, context);
                sourceMetadata.computeIfAbsent(
                        chart.sourceResultId(),
                        id -> results.resolveMetadata(id, messages, context));
                replacement = converter.chart(chart);
            } else {
                replacement =
                        renderedTables.computeIfAbsent(
                                resultId, id -> renderTable(id, messages, context, sourceMetadata));
            }
            matcher.appendReplacement(content, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(content);
        if (sourceMetadata.isEmpty()) {
            throw invalid("Report requires valid result references from this conversation.");
        }
        for (var snapshot : List.copyOf(sourceMetadata.values())) {
            String sourceId = snapshot.sourceResultId();
            while (StringUtils.hasText(sourceId) && !sourceMetadata.containsKey(sourceId)) {
                var source = results.resolveMetadata(sourceId, messages, context);
                sourceMetadata.put(sourceId, source);
                sourceId = source.sourceResultId();
            }
        }
        content.append("\n\n## 数据来源\n");
        sourceMetadata.values().forEach(source -> content.append(converter.provenance(source)));
        return content.toString();
    }

    private String renderTable(
            String resultId,
            List<Msg> messages,
            ToolCallContext context,
            Map<String, QuerySnapshotBo> sourceMetadata) {
        var snapshot =
                results.resolve(
                        resultId,
                        messages,
                        context,
                        metadata -> {
                            requireTableSize(metadata);
                            sourceMetadata.put(resultId, metadata);
                        });
        return converter.table(snapshot);
    }

    private void requireTableSize(QuerySnapshotBo metadata) {
        if (metadata.result().totalRows() > 200) {
            throw invalid(
                    "Report tables support at most 200 rows. Aggregate the result in Python or"
                            + " export the complete data to a file.");
        }
    }

    private BusinessException invalid(String message) {
        return BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST).message(message).toException();
    }
}
