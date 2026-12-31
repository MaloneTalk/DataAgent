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
package io.github.malonetalk.helper.asset;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.ChartOptionsBo;
import io.github.malonetalk.model.bo.ChartReferenceLineBo;
import io.github.malonetalk.model.bo.ChartSpecBo;
import io.github.malonetalk.model.bo.QueryResult;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

/** 图表规格与结果数据的公共校验；只检查输入快照，不查询数据或替代来源 SQL 的重新授权。 */
@Component
@RequiredArgsConstructor
public class ChartValidationHelper {
    private static final Set<String> CHART_TYPES =
            Set.of(
                    "bar",
                    "line",
                    "pie",
                    "scatter",
                    "combo",
                    "stacked_bar",
                    "horizontal_bar",
                    "heatmap",
                    "waterfall");
    private static final Set<String> NULLABLE_MEASURES =
            Set.of("bar", "line", "combo", "stacked_bar", "horizontal_bar", "heatmap");
    private static final Set<String> REFERENCE_TYPES = Set.of("constant", "average", "min", "max");
    private static final int MAX_SERIES = 20;
    private static final int MAX_CHART_BYTES = 256 * 1024;
    private final ObjectMapper objectMapper;

    /** 校验字段映射与图表专属选项，拒绝不能实际渲染或含义不明确的配置。 */
    public void validateSpec(String resultId, ChartSpecBo spec) {
        if (spec == null
                || !StringUtils.hasText(resultId)
                || !StringUtils.hasText(spec.chartType())
                || !CHART_TYPES.contains(spec.chartType())
                || !StringUtils.hasText(spec.title())
                || !StringUtils.hasText(spec.xField())
                || CollectionUtils.isEmpty(spec.yFields())
                || spec.yFields().stream().anyMatch(field -> !StringUtils.hasText(field))) {
            throw invalid(
                    "Specify a result_id, a supported chart_type, title, x_field and y_fields.");
        }
        if (new HashSet<>(spec.yFields()).size() != spec.yFields().size()) {
            throw invalid("y_fields must not contain duplicate fields.");
        }
        if (Set.of("pie", "heatmap", "waterfall").contains(spec.chartType())
                && (spec.yFields().size() != 1 || StringUtils.hasText(spec.seriesField()))) {
            throw invalid(
                    "Pie, heatmap and waterfall charts require one y field and no series_field.");
        }
        validateOptions(spec);
        validateReferenceLines(spec);
    }

    /** 对已校验的规格检查行数、字段存在性、数值、维度唯一性和系列上限。 */
    public void validateData(ChartSpecBo spec, QueryResult result) {
        validateShape(spec, result);
        for (String field : spec.yFields()) validateNumbers(result, spec, field);
        validateDimensions(spec, result);
        if ("waterfall".equals(spec.chartType())) validateWaterfall(spec, result);
    }

    /** 对最终展示格式校验字节上限，防止图表响应或报告内嵌内容超过原有 256 KiB 边界。 */
    public void validatePayload(Map<String, Object> payload) {
        try {
            if (objectMapper.writeValueAsBytes(payload).length > MAX_CHART_BYTES)
                throw invalid("Chart data exceeds 256 KiB. Aggregate the data or export a file.");
        } catch (JsonProcessingException exception) {
            throw BusinessErrorBuilder.forType(ErrorType.OPERATION_FAILED)
                    .message("Failed to serialize chart data.")
                    .cause(exception)
                    .toException();
        }
    }

    private void validateOptions(ChartSpecBo spec) {
        ChartOptionsBo options = spec.options();
        List<String> lines = options.lineFields();
        if ("combo".equals(spec.chartType())) {
            if (lines.isEmpty()
                    || lines.size() >= spec.yFields().size()
                    || lines.stream().anyMatch(field -> !StringUtils.hasText(field))
                    || new HashSet<>(lines).size() != lines.size()
                    || !spec.yFields().containsAll(lines)) {
                throw invalid(
                        "Combo lineFields must be a nonempty proper subset of y_fields without"
                                + " duplicates.");
            }
        } else if (!lines.isEmpty()) {
            throw invalid("options.lineFields is only supported for combo charts.");
        }
        if ("heatmap".equals(spec.chartType())) {
            if (!StringUtils.hasText(options.heatmapYField()))
                throw invalid("Heatmap charts require options.heatmapYField.");
        } else if (StringUtils.hasText(options.heatmapYField())) {
            throw invalid("options.heatmapYField is only supported for heatmap charts.");
        }
        if (!"waterfall".equals(spec.chartType()) && StringUtils.hasText(options.totalField()))
            throw invalid("options.totalField is only supported for waterfall charts.");
        if ("waterfall".equals(spec.chartType())
                && StringUtils.hasText(options.totalField())
                && (options.totalField().equals(spec.xField())
                        || spec.yFields().contains(options.totalField())))
            throw invalid("Waterfall totalField must be separate from x_field and y_fields.");
        if ("pie".equals(spec.chartType()) && options.dataZoom())
            throw invalid("Pie charts do not support dataZoom.");
    }

    private void validateReferenceLines(ChartSpecBo spec) {
        List<ChartReferenceLineBo> lines = spec.options().referenceLines();
        if (lines.size() > 10) throw invalid("Charts support at most 10 reference lines.");
        if (!lines.isEmpty() && Set.of("pie", "heatmap").contains(spec.chartType()))
            throw invalid("Pie and heatmap charts do not support referenceLines.");
        for (ChartReferenceLineBo line : lines) {
            if (line == null
                    || !StringUtils.hasText(line.field())
                    || !spec.yFields().contains(line.field())
                    || !StringUtils.hasText(line.type())
                    || !REFERENCE_TYPES.contains(line.type())) {
                throw invalid(
                        "Reference lines require a field from y_fields and type constant, average,"
                                + " min or max.");
            }
            if ("waterfall".equals(spec.chartType()) && !"constant".equals(line.type()))
                throw invalid(
                        "Waterfall reference lines must use constant on the cumulative value"
                                + " axis.");
            if ("constant".equals(line.type())) {
                if (line.value() == null || !Double.isFinite(line.value()))
                    throw invalid("Constant reference lines require a finite numeric value.");
            } else if (line.value() != null) {
                throw invalid("Only constant reference lines accept value.");
            }
        }
    }

    private void validateShape(ChartSpecBo spec, QueryResult result) {
        if (result.rows().size() > 2_000) {
            throw invalid(
                    "Charts support at most 2000 rows. Aggregate the data in SQL or Python; export"
                            + " detailed data instead.");
        }
        if (result.rows().isEmpty()) throw invalid("Query result is empty.");
        var fields = new HashSet<>(spec.yFields());
        fields.add(spec.xField());
        if (StringUtils.hasText(spec.seriesField())) fields.add(spec.seriesField());
        if (StringUtils.hasText(spec.options().heatmapYField()))
            fields.add(spec.options().heatmapYField());
        if (StringUtils.hasText(spec.options().totalField()))
            fields.add(spec.options().totalField());
        if (!result.columns().containsAll(fields))
            throw invalid("Chart fields must exist in the query result.");
    }

    private void validateDimensions(ChartSpecBo spec, QueryResult result) {
        if ("heatmap".equals(spec.chartType())) {
            validateHeatmapDimensions(spec, result);
            return;
        }
        Set<List<String>> dimensions = new HashSet<>();
        Set<String> groups = new HashSet<>();
        for (Map<String, Object> row : result.rows()) {
            Object x =
                    requireDimension(
                            row,
                            spec.xField(),
                            "x_field contains null. Handle missing dimensions in SQL.");
            String group =
                    StringUtils.hasText(spec.seriesField())
                            ? requireDimension(
                                            row,
                                            spec.seriesField(),
                                            "series_field contains null. Handle it in SQL.")
                                    .toString()
                            : "";
            groups.add(group);
            if ((long) groups.size() * spec.yFields().size() > MAX_SERIES) {
                throw invalid(
                        "Charts support at most "
                                + MAX_SERIES
                                + " series. Reduce y_fields or filter series_field in SQL.");
            }
            if ("scatter".equals(spec.chartType())) {
                if (!(x instanceof Number number) || !Double.isFinite(number.doubleValue())) {
                    throw invalid("Scatter charts require a numeric x_field.");
                }
            } else if (!dimensions.add(List.of(x.toString(), group))) {
                throw invalid(
                        "Duplicate displayed chart dimensions. Aggregate by x_field and"
                                + " series_field in SQL or Python.");
            }
        }
    }

    /** 热力图只有一个数值系列；两个类别维度确定唯一格子，不将类别数量当作系列数量。 */
    private void validateHeatmapDimensions(ChartSpecBo spec, QueryResult result) {
        Set<List<String>> dimensions = new HashSet<>();
        for (var row : result.rows()) {
            String x =
                    requireDimension(row, spec.xField(), "Heatmap x_field contains null.")
                            .toString();
            String y =
                    requireDimension(
                                    row,
                                    spec.options().heatmapYField(),
                                    "Heatmap heatmapYField contains null.")
                            .toString();
            if (!dimensions.add(List.of(x, y)))
                throw invalid(
                        "Duplicate displayed heatmap coordinates. Aggregate by both category fields"
                                + " first.");
        }
    }

    /** 瀑布图沿输入顺序累计；总值行重置累计值，不自动补总计或把空值当作零。 */
    private void validateWaterfall(ChartSpecBo spec, QueryResult result) {
        double cumulative = 0;
        for (var row : result.rows()) {
            double value = ((Number) row.get(spec.yFields().get(0))).doubleValue();
            cumulative =
                    isWaterfallTotal(row, spec.options().totalField()) ? value : cumulative + value;
            if (!Double.isFinite(cumulative))
                throw invalid(
                        "Waterfall cumulative values must remain finite. Reduce the value range"
                                + " before charting.");
        }
    }

    private boolean isWaterfallTotal(Map<String, Object> row, String field) {
        if (!StringUtils.hasText(field)) return false;
        Object flag = row.get(field);
        if (flag instanceof Boolean value) return value;
        if (flag instanceof Number number && Double.isFinite(number.doubleValue())) {
            BigDecimal value = new BigDecimal(number.toString());
            if (value.compareTo(BigDecimal.ZERO) == 0) return false;
            if (value.compareTo(BigDecimal.ONE) == 0) return true;
        }
        throw invalid("Waterfall totalField must contain only booleans or numeric 0/1 values.");
    }

    private Object requireDimension(Map<String, Object> row, String field, String message) {
        return Optional.ofNullable(row.get(field)).orElseThrow(() -> invalid(message));
    }

    private void validateNumbers(QueryResult result, ChartSpecBo spec, String field) {
        boolean hasUsableValue = false;
        boolean pie = "pie".equals(spec.chartType());
        for (Map<String, Object> row : result.rows()) {
            Optional<Object> value = Optional.ofNullable(row.get(field));
            if (value.isEmpty() && NULLABLE_MEASURES.contains(spec.chartType())) continue;
            Number number =
                    value.filter(Number.class::isInstance)
                            .map(Number.class::cast)
                            .filter(candidate -> Double.isFinite(candidate.doubleValue()))
                            .orElseThrow(() -> invalid("Chart measure must be numeric: " + field));
            if (pie && number.doubleValue() < 0) {
                throw invalid("Pie charts cannot contain negative values.");
            }
            hasUsableValue |= !pie || number.doubleValue() > 0;
        }
        if (!hasUsableValue)
            throw invalid(
                    pie
                            ? "Pie charts require at least one positive value."
                            : "Chart measure has no numeric values: " + field);
    }

    private BusinessException invalid(String message) {
        return BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST).message(message).toException();
    }
}
