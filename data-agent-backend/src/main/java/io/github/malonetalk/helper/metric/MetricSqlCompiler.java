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

import static io.github.malonetalk.utils.RequestAssertUtils.requireNonNull;

import io.github.malonetalk.enums.MetricCalculationType;
import io.github.malonetalk.enums.MetricDefinitionType;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.helper.semantic.SemanticAvailabilityHelper;
import io.github.malonetalk.helper.sql.SqlExpressionHelper;
import io.github.malonetalk.model.bo.JoinPathResultBo.JoinStep;
import io.github.malonetalk.model.bo.MetricExecutionRequestBo;
import io.github.malonetalk.model.bo.MetricExecutionRequestBo.Grain;
import io.github.malonetalk.model.bo.MetricExecutionRequestBo.TimeRange;
import io.github.malonetalk.model.bo.MetricInfoBo;
import io.github.malonetalk.model.po.ColumnInfo;
import io.github.malonetalk.utils.DateTimeUtils;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Collectors;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.schema.Table;
import org.springframework.util.StringUtils;

/** 一次请求生成一条聚合 SELECT。只有已解析的物理列、口径及结构化参数可进入 SQL。 */
public final class MetricSqlCompiler {
    private final String base;
    private final String dialect;
    private final String quote;
    private final List<JoinStep> joins;
    private final Map<String, String> aliases = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    private final Map<String, ColumnInfo> columns = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

    public MetricSqlCompiler(
            String dialect, String base, List<ColumnInfo> columns, List<JoinStep> joins) {
        this.dialect = dialect.toLowerCase(Locale.ROOT);
        this.base = base;
        this.joins = joins;
        quote =
                switch (this.dialect) {
                    case "mysql", "oceanbase", "clickhouse" -> "`";
                    default -> "\"";
                };
        aliases.put(base, "t0");
        for (var join : joins) aliases.put(join.toTable(), "t" + aliases.size());
        for (var c : columns) {
            if (this.columns.put(c.getTableName() + "." + c.getColumnName(), c) != null)
                throw invalid("字段名存在歧义");
        }
    }

    public String compile(
            MetricExecutionRequestBo request, List<String> roots, List<MetricInfoBo> metrics) {
        List<String> where = new ArrayList<>();
        List<String> groups = new ArrayList<>();
        Map<String, String> outputs = new LinkedHashMap<>();
        for (String dimension : request.dimensions()) {
            var column = field(dimension);
            String expression = reference(column);
            groups.add(expression);
            output(outputs, column.getColumnName(), expression);
        }
        for (var filter : request.filters()) {
            var column = field(filter.field());
            where.add(
                    MetricFilterHelper.condition(
                            reference(column), column.getTypeName(), dialect, filter));
        }
        var conditions = conditions(request, metrics);
        where.addAll(conditions.where());
        request.timeGrain()
                .ifPresent(
                        grain -> {
                            String time =
                                    conditions
                                            .commonTime()
                                            .orElseThrow(() -> invalid("分桶要求所有基础指标使用相同时间字段"));
                            String expression = bucket(time, grain);
                            groups.add(expression);
                            output(outputs, "time_bucket", expression);
                        });
        var aggregation =
                new MetricAggregationHelper(metrics, conditions.perMetric(), this::rowExpression);
        aggregation.compile(roots).forEach((key, sql) -> output(outputs, key, sql));
        String projection =
                outputs.entrySet().stream()
                        .map(e -> e.getValue() + " AS " + quote(e.getKey()))
                        .collect(Collectors.joining(", "));
        StringBuilder sql =
                new StringBuilder("SELECT ").append(projection).append(" FROM ").append(from());
        if (!where.isEmpty()) sql.append(" WHERE ").append(String.join(" AND ", where));
        if (!groups.isEmpty()) sql.append(" GROUP BY ").append(String.join(", ", groups));
        List<String> orders = new ArrayList<>();
        for (var order : request.orderBy()) {
            if (order == null || !outputs.containsKey(order.field()) || order.direction() == null)
                throw invalid("排序必须指定输出列名和 ASC 或 DESC");
            orders.add(quote(order.field()) + " " + order.direction().name());
        }
        if (!orders.isEmpty()) sql.append(" ORDER BY ").append(String.join(", ", orders));
        request.limit()
                .ifPresent(
                        n -> {
                            if (n < 1 || orders.isEmpty())
                                throw invalid("limit 必须为正数且同时指定 order_by");
                            sql.append(" LIMIT ").append(n);
                        });
        return sql.toString();
    }

    private String from() {
        var sql = new StringBuilder(quote(base)).append(" t0");
        for (var join : joins) {
            String left = aliases.get(join.fromTable());
            String right = aliases.get(join.toTable());
            String on =
                    join.columnPairs().stream()
                            .map(
                                    pair ->
                                            left
                                                    + "."
                                                    + quote(pair.from())
                                                    + " = "
                                                    + right
                                                    + "."
                                                    + quote(pair.to()))
                            .collect(Collectors.joining(" AND "));
            sql.append(" LEFT JOIN ")
                    .append(quote(join.toTable()))
                    .append(" ")
                    .append(right)
                    .append(" ON ")
                    .append(on);
        }
        return sql.toString();
    }

    private record Conditions(
            List<String> where, Map<String, String> perMetric, Optional<String> commonTime) {}

    private Conditions conditions(MetricExecutionRequestBo request, List<MetricInfoBo> metrics) {
        List<String> where = new ArrayList<>();
        Map<String, String> predicates = new LinkedHashMap<>();
        Map<String, String> timeFields = new LinkedHashMap<>();
        for (var metric : metrics) {
            if (metric.getCalculationType() == MetricCalculationType.SNAPSHOT)
                throw invalid("暂不支持自动执行快照指标");
            if (metric.getDefinitionType() == MetricDefinitionType.FORMULA) continue;
            String key = metric.getMetricKey();
            String filter =
                    StringUtils.hasText(metric.getFilters())
                            ? "("
                                    + rowExpression(
                                            MetricExpressionHelper.parse(metric.getFilters()))
                                    + ")"
                            : "";
            predicates.put(key, filter);
            if (request.timeRange().isPresent() || request.timeGrain().isPresent()) {
                if (!StringUtils.hasText(metric.getTimeField())) throw invalid("指标未配置时间字段");
                if (!(MetricExpressionHelper.parse(metric.getTimeField()) instanceof Column time))
                    throw invalid("时间字段必须是来源表的物理列");
                var column = sourceColumn(time);
                MetricFilterHelper.requireTimeType(column.getTypeName(), dialect);
                timeFields.put(key, reference(column));
            }
        }
        var times = timeFields.values().stream().distinct().toList();
        Optional<String> commonTime =
                times.size() == 1 ? Optional.of(times.get(0)) : Optional.empty();
        // 共享时间范围只下推一次。时间列不同时，各基础指标按自己的列筛选。
        if (request.timeRange().isPresent()) {
            var range = request.timeRange().get();
            if (commonTime.isPresent()) where.add(range(commonTime.get(), range));
            else
                predicates.replaceAll(
                        (key, filter) ->
                                (filter.isEmpty() ? "" : filter + " AND ")
                                        + range(timeFields.get(key), range));
        }
        // 相同谓词仅下推一次。不同口径取并集限制扫描范围，逐个聚合再独立判断，避免无关行形成空分组。
        var distinct = predicates.values().stream().distinct().toList();
        if (!distinct.contains("")) where.add("(" + String.join(" OR ", distinct) + ")");
        return new Conditions(where, distinct.size() == 1 ? Map.of() : predicates, commonTime);
    }

    private String range(String time, TimeRange range) {
        requireNonNull(range.start(), "缺少 start");
        requireNonNull(range.end(), "缺少 end");
        try {
            var start = DateTimeUtils.parseDate(range.start());
            var end = DateTimeUtils.parseDate(range.end());
            if (!start.isBefore(end)) throw invalid("时间范围 end 必须晚于 start");
            return time + " >= '" + start + "' AND " + time + " < '" + end + "'";
        } catch (DateTimeParseException exception) {
            throw invalid("日期格式须为 YYYY-MM-DD");
        }
    }

    private String bucket(String time, Grain grain) {
        if (!dialect.equals("mysql") && !dialect.equals("oceanbase"))
            throw invalid("当前数据源暂不支持时间分桶");
        return switch (grain) {
            case DAY -> "DATE(" + time + ")";
            case WEEK -> "DATE_FORMAT(" + time + ", '%x-W%v')";
            case MONTH -> "DATE_FORMAT(" + time + ", '%Y-%m')";
            case QUARTER -> "CONCAT(YEAR(" + time + "), '-Q', QUARTER(" + time + "))";
            case YEAR -> "YEAR(" + time + ")";
        };
    }

    private ColumnInfo field(String name) {
        var column = columns.get(name.contains(".") ? name : base + "." + name);
        if (column == null || !SemanticAvailabilityHelper.isColumnAvailable(column))
            throw invalid("维度或过滤字段不可用，请确认字段名和权限");
        return column;
    }

    private ColumnInfo sourceColumn(Column c) {
        var column = columns.get(base + "." + c.getUnquotedColumnName());
        if (column == null) throw invalid("指标字段不可用");
        return column;
    }

    private String reference(ColumnInfo c) {
        return aliases.get(c.getTableName()) + "." + quote(c.getColumnName());
    }

    /** 度量、固定条件和时间字段均绑定事实表，避免增加 JOIN 后未限定列产生歧义。 */
    private String rowExpression(Expression expression) {
        new SqlExpressionHelper(
                        c -> {
                            var column = sourceColumn(c);
                            c.setTable(new Table("t0"));
                            c.setColumnName(quote(column.getColumnName()));
                        },
                        nested -> {
                            throw invalid("指标不允许子查询");
                        },
                        all -> {
                            throw invalid("此处不允许通配符");
                        },
                        () -> {
                            throw invalid("聚合参数和固定过滤条件中不允许使用聚合函数");
                        })
                .inspect(expression);
        return expression.toString();
    }

    private void output(Map<String, String> outputs, String name, String expression) {
        if (outputs.keySet().stream().anyMatch(name::equalsIgnoreCase)) throw invalid("输出列名重复");
        outputs.put(name, expression);
    }

    private String quote(String identifier) {
        return quote + identifier.replace(quote, quote + quote) + quote;
    }

    static BusinessException invalid(String message) {
        return BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST).message(message).toException();
    }
}
