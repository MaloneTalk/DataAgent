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
import io.github.malonetalk.model.bo.MetricExecutionRequestBo.Comparison;
import io.github.malonetalk.model.bo.MetricExecutionRequestBo.Direction;
import io.github.malonetalk.model.bo.MetricExecutionRequestBo.Grain;
import io.github.malonetalk.model.bo.MetricExecutionRequestBo.TimeRange;
import io.github.malonetalk.model.bo.MetricInfoBo;
import io.github.malonetalk.model.po.ColumnInfo;
import io.github.malonetalk.utils.DateTimeUtils;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import net.sf.jsqlparser.expression.Alias;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.Function;
import net.sf.jsqlparser.expression.LongValue;
import net.sf.jsqlparser.expression.StringValue;
import net.sf.jsqlparser.expression.operators.conditional.AndExpression;
import net.sf.jsqlparser.expression.operators.conditional.OrExpression;
import net.sf.jsqlparser.expression.operators.relational.EqualsTo;
import net.sf.jsqlparser.expression.operators.relational.GreaterThanEquals;
import net.sf.jsqlparser.expression.operators.relational.MinorThan;
import net.sf.jsqlparser.expression.operators.relational.ParenthesedExpressionList;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.schema.Table;
import net.sf.jsqlparser.statement.select.Join;
import net.sf.jsqlparser.statement.select.Limit;
import net.sf.jsqlparser.statement.select.OrderByElement;
import net.sf.jsqlparser.statement.select.PlainSelect;
import org.springframework.util.StringUtils;

/** 一次请求生成一条聚合 SELECT。只有已解析的物理列、口径及结构化参数可进入 SQL。 */
public final class MetricSqlCompiler {
    private static final int MAX_SQL_LENGTH = 256 * 1024;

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
        var select = from();
        List<Expression> where = new ArrayList<>();
        Map<String, Expression> outputs = new LinkedHashMap<>();
        for (String dimension : request.dimensions()) {
            var column = field(dimension);
            var expression = reference(column);
            select.addGroupByColumnReference(expression);
            output(outputs, column.getColumnName(), expression);
        }
        for (var filter : request.filters()) {
            var column = field(filter.field());
            where.add(
                    MetricFilterHelper.condition(
                            reference(column), column.getTypeName(), dialect, filter));
        }
        var conditions = conditions(request, metrics, where);
        request.timeGrain()
                .ifPresent(
                        grain -> {
                            var time =
                                    conditions
                                            .commonTime()
                                            .orElseThrow(() -> invalid("分桶要求所有基础指标使用相同时间字段"));
                            var expression = bucket(reference(time), grain);
                            select.addGroupByColumnReference(expression);
                            output(outputs, "time_bucket", expression);
                        });
        addMetrics(roots, metrics, conditions, outputs);
        outputs.forEach((name, expr) -> select.addSelectItem(expr, new Alias(quote(name))));
        where.stream().reduce(AndExpression::new).ifPresent(select::setWhere);
        for (var order : request.orderBy()) {
            if (order == null || !outputs.containsKey(order.field()) || order.direction() == null)
                throw invalid("排序必须指定输出列名和 ASC 或 DESC");
            select.addOrderByElements(
                    new OrderByElement()
                            .withExpression(new Column(quote(order.field())))
                            .withAsc(order.direction() == Direction.ASC)
                            .withAscDescPresent(true));
        }
        request.limit()
                .ifPresent(
                        n -> {
                            if (n < 1 || request.orderBy().isEmpty())
                                throw invalid("limit 必须为正数且同时指定 order_by");
                            select.setLimit(new Limit().withRowCount(new LongValue(n)));
                        });
        var sql = select.toString();
        requireLength(sql.length());
        return sql;
    }

    private void addMetrics(
            List<String> roots,
            List<MetricInfoBo> metrics,
            Conditions conditions,
            Map<String, Expression> outputs) {
        var aggregation =
                new MetricAggregationHelper(metrics, conditions.perMetric(), this::rowExpression);
        var current = aggregation.compile(roots, conditions.comparison().map(Periods::current));
        var previous =
                conditions
                        .comparison()
                        .map(p -> aggregation.compile(roots, Optional.of(p.previous())));
        // 增长率再次引用两期完整公式。先限制投影展开，再校验含 JOIN、过滤等在内的最终 SQL。
        int length = 0;
        for (String key : roots) {
            var value = current.get(key);
            output(outputs, key, value.expression());
            length += value.length();
            if (previous.isPresent()) {
                var prior = previous.get().get(key);
                length += value.length() + 2 * prior.length();
                output(outputs, key + "_previous", prior.expression());
                output(
                        outputs,
                        key + "_growth",
                        MetricAggregationHelper.growth(value.expression(), prior.expression()));
            }
            requireLength(length);
        }
    }

    private static void requireLength(int length) {
        if (length > MAX_SQL_LENGTH) throw invalid("指标查询过长，请减少指标或过滤条件");
    }

    private PlainSelect from() {
        var select = new PlainSelect().withFromItem(table(base));
        for (var join : joins) {
            var left = new Table(aliases.get(join.fromTable()));
            var right = new Table(aliases.get(join.toTable()));
            var on =
                    join.columnPairs().stream()
                            .<Expression>map(
                                    pair ->
                                            new EqualsTo(
                                                    new Column(left, quote(pair.from())),
                                                    new Column(right, quote(pair.to()))))
                            .reduce(AndExpression::new)
                            .orElseThrow(() -> invalid("缺少关联键"));
            select.addJoins(
                    new Join()
                            .withLeft(true)
                            .withRightItem(table(join.toTable()))
                            .addOnExpression(on));
        }
        return select;
    }

    private Table table(String name) {
        return new Table(quote(name)).withAlias(new Alias(aliases.get(name), false));
    }

    private record Periods(Expression current, Expression previous) {}

    private record Conditions(
            Map<String, Expression> perMetric,
            Optional<ColumnInfo> commonTime,
            Optional<Periods> comparison) {}

    private Conditions conditions(
            MetricExecutionRequestBo request, List<MetricInfoBo> metrics, List<Expression> where) {
        Map<String, Expression> predicates = new LinkedHashMap<>();
        Map<String, ColumnInfo> timeFields = new LinkedHashMap<>();
        int baseCount = 0;
        for (var metric : metrics) {
            if (metric.getCalculationType() == MetricCalculationType.SNAPSHOT)
                throw invalid("暂不支持自动执行快照指标");
            if (metric.getDefinitionType() == MetricDefinitionType.FORMULA) continue;
            baseCount++;
            String key = metric.getMetricKey();
            if (StringUtils.hasText(metric.getFilters())) {
                var filter = rowExpression(MetricExpressionHelper.parse(metric.getFilters()));
                predicates.put(key, new ParenthesedExpressionList<>(filter));
            }
            if (request.timeRange().isPresent() || request.timeGrain().isPresent()) {
                if (!StringUtils.hasText(metric.getTimeField())) throw invalid("指标未配置时间字段");
                if (!(MetricExpressionHelper.parse(metric.getTimeField()) instanceof Column time))
                    throw invalid("时间字段必须是来源表的物理列");
                var column = sourceColumn(time);
                MetricFilterHelper.requireTimeType(column.getTypeName(), dialect);
                timeFields.put(key, column);
            }
        }
        var times = timeFields.values().stream().distinct().toList();
        Optional<ColumnInfo> common =
                times.size() == 1 ? Optional.of(times.get(0)) : Optional.empty();
        var range = request.timeRange().map(DateRange::parse);
        var comparison =
                request.comparison()
                        .map(
                                mode -> {
                                    if (request.timeGrain().isPresent())
                                        throw invalid("同比和月环比暂不支持同时指定 time_grain");
                                    var current =
                                            range.orElseThrow(
                                                    () -> invalid("同比和月环比必须指定 time_range"));
                                    var time =
                                            common.orElseThrow(
                                                    () -> invalid("同比和月环比要求所有基础指标使用相同时间字段"));
                                    return current.periods(mode, reference(time));
                                });
        // 仅扫描两个区间的并集，避免同比中间月份产生无关分组。
        comparison.ifPresent(
                p ->
                        where.add(
                                new ParenthesedExpressionList<>(
                                        new OrExpression(p.current(), p.previous()))));
        if (comparison.isEmpty() && range.isPresent()) {
            var dates = range.get();
            if (common.isPresent()) where.add(dates.condition(reference(common.get())));
            else
                timeFields.forEach(
                        (key, time) ->
                                predicates.merge(
                                        key, dates.condition(reference(time)), AndExpression::new));
        }
        // 所有指标都有条件才可以下推并集。仅用规范化表达式文本判重，参与查询的始终是 AST 节点。
        if (predicates.size() == baseCount) {
            Map<String, Expression> distinct = new LinkedHashMap<>();
            predicates.values().forEach(p -> distinct.putIfAbsent(p.toString(), p));
            distinct.values().stream()
                    .reduce(OrExpression::new)
                    .ifPresent(union -> where.add(new ParenthesedExpressionList<>(union)));
            if (distinct.size() == 1) predicates.clear();
        }
        return new Conditions(predicates, common, comparison);
    }

    private record DateRange(LocalDate start, LocalDate end) {
        DateRange {
            if (start.getYear() < 1 || end.getYear() > 9999) throw invalid("日期须使用四位公元年份");
        }

        static DateRange parse(TimeRange range) {
            requireNonNull(range.start(), "缺少 start");
            requireNonNull(range.end(), "缺少 end");
            try {
                var start = DateTimeUtils.parseDate(range.start());
                var end = DateTimeUtils.parseDate(range.end());
                if (!start.isBefore(end)) throw invalid("时间范围 end 必须晚于 start");
                return new DateRange(start, end);
            } catch (DateTimeParseException exception) {
                throw invalid("日期格式须为 YYYY-MM-DD");
            }
        }

        Periods periods(Comparison mode, Column time) {
            if (start.getDayOfMonth() != 1 || end.getDayOfMonth() != 1)
                throw invalid("同比和月环比要求完整自然月，start 和 end 均须为月初");
            if (mode == Comparison.MOM && !start.plusMonths(1).equals(end))
                throw invalid("月环比仅支持单个完整自然月");
            int months = mode == Comparison.YOY ? 12 : 1;
            var previous = new DateRange(start.minusMonths(months), end.minusMonths(months));
            return new Periods(condition(time), previous.condition(time));
        }

        Expression condition(Column time) {
            return new AndExpression(
                    new GreaterThanEquals(time, new StringValue(start.toString())),
                    new MinorThan(time, new StringValue(end.toString())));
        }
    }

    private Expression bucket(Column time, Grain grain) {
        if (!dialect.equals("mysql") && !dialect.equals("oceanbase"))
            throw invalid("当前数据源暂不支持时间分桶");
        return switch (grain) {
            case DAY -> new Function("DATE", time);
            case WEEK -> new Function("DATE_FORMAT", time, new StringValue("%x-W%v"));
            case MONTH -> new Function("DATE_FORMAT", time, new StringValue("%Y-%m"));
            case QUARTER ->
                    new Function(
                            "CONCAT",
                            new Function("YEAR", time),
                            new StringValue("-Q"),
                            new Function("QUARTER", time));
            case YEAR -> new Function("YEAR", time);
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

    private Column reference(ColumnInfo c) {
        return new Column(new Table(aliases.get(c.getTableName())), quote(c.getColumnName()));
    }

    /** 度量、固定条件和时间字段均绑定事实表，避免增加 JOIN 后未限定列产生歧义。 */
    private Expression rowExpression(Expression expression) {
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
        return expression;
    }

    private void output(Map<String, Expression> outputs, String name, Expression expression) {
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
