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

import static io.github.malonetalk.helper.metric.MetricQueryValidation.invalid;
import static io.github.malonetalk.utils.RequestAssertUtils.requireNonNull;

import io.github.malonetalk.model.bo.MetricExecutionRequestBo;
import io.github.malonetalk.model.bo.MetricExecutionRequestBo.Comparison;
import io.github.malonetalk.model.bo.MetricExecutionRequestBo.Grain;
import io.github.malonetalk.model.bo.MetricExecutionRequestBo.TimeRange;
import io.github.malonetalk.model.po.ColumnInfo;
import io.github.malonetalk.utils.DateTimeUtils;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.Function;
import net.sf.jsqlparser.expression.StringValue;
import net.sf.jsqlparser.expression.operators.conditional.AndExpression;
import net.sf.jsqlparser.expression.operators.conditional.OrExpression;
import net.sf.jsqlparser.expression.operators.relational.GreaterThanEquals;
import net.sf.jsqlparser.expression.operators.relational.MinorThan;
import net.sf.jsqlparser.expression.operators.relational.ParenthesedExpressionList;
import net.sf.jsqlparser.schema.Column;

/** 计算同一查询中各基础指标的时间条件、比较区间和时间分桶。 */
final class MetricTimeHelper {
    private MetricTimeHelper() {}

    record Periods(Expression current, Expression previous) {}

    record Plan(Optional<Expression> bucket, Optional<Periods> comparison) {}

    /** 公共区间下推到 WHERE。时间字段不同时按各指标单独合并，避免彼此过滤。 */
    static Plan apply(
            MetricExecutionRequestBo request,
            String dialect,
            Map<String, ColumnInfo> timeFields,
            java.util.function.Function<ColumnInfo, Column> reference,
            Map<String, Expression> predicates,
            List<Expression> where) {
        var times = timeFields.values().stream().distinct().toList();
        Optional<ColumnInfo> common =
                times.size() == 1 ? Optional.of(times.get(0)) : Optional.empty();
        var range = request.timeRange().map(value -> DateRange.parse(value, dialect));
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
                                    return current.periods(mode, reference.apply(time));
                                });
        // 仅扫描两个区间的并集，避免同比中间月份产生无关分组。
        comparison.ifPresent(
                p ->
                        where.add(
                                new ParenthesedExpressionList<>(
                                        new OrExpression(p.current(), p.previous()))));
        if (comparison.isEmpty() && range.isPresent()) {
            var dates = range.get();
            if (common.isPresent()) where.add(dates.condition(reference.apply(common.get())));
            else
                timeFields.forEach(
                        (key, time) ->
                                predicates.merge(
                                        key,
                                        dates.condition(reference.apply(time)),
                                        AndExpression::new));
        }
        var bucket =
                request.timeGrain()
                        .map(
                                grain ->
                                        bucket(
                                                dialect,
                                                reference.apply(
                                                        common.orElseThrow(
                                                                () ->
                                                                        invalid(
                                                                                "分桶要求所有基础指标使用相同时间字段"))),
                                                grain));
        return new Plan(bucket, comparison);
    }

    static StringValue filterLiteral(String text, boolean dateTime, String dialect) {
        try {
            if (!dateTime || text.length() == 10) {
                var date = DateTimeUtils.parseDate(text);
                requireDate(date, dialect);
                return new StringValue(date.toString());
            }
            var time = DateTimeUtils.parseDateTime(text);
            requireDate(time.toLocalDate(), dialect);
            // MySQL 最多保留微秒。截断非零纳秒会改变等值或区间边界命中的行。
            if ("mysql".equals(dialect) && time.getNano() % 1000 != 0)
                throw invalid("MySQL 日期时间过滤值最多支持微秒精度");
            return new StringValue(
                    time.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME).replace('T', ' '));
        } catch (DateTimeException exception) {
            throw invalid("日期或日期时间过滤值无效");
        }
    }

    /** 显式范围、推导出的比较期和单列过滤都要校验，避免数据库将越界日期隐式转换。 */
    private static void requireDate(LocalDate date, String dialect) {
        int year = date.getYear();
        if (year < 1 || year > 9999) throw invalid("日期须使用四位公元年份");
        if ("mysql".equals(dialect) && year < 1000) throw invalid("MySQL 日期年份须在 1000 至 9999 之间");
    }

    private record DateRange(LocalDate start, LocalDate end, String dialect) {
        DateRange {
            requireDate(start, dialect);
            requireDate(end, dialect);
        }

        static DateRange parse(TimeRange range, String dialect) {
            requireNonNull(range.start(), "缺少 start");
            requireNonNull(range.end(), "缺少 end");
            try {
                var start = DateTimeUtils.parseDate(range.start());
                var end = DateTimeUtils.parseDate(range.end());
                if (!start.isBefore(end)) throw invalid("时间范围 end 必须晚于 start");
                return new DateRange(start, end, dialect);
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
            var previous =
                    new DateRange(start.minusMonths(months), end.minusMonths(months), dialect);
            return new Periods(condition(time), previous.condition(time));
        }

        Expression condition(Column time) {
            return new AndExpression(
                    new GreaterThanEquals(time, new StringValue(start.toString())),
                    new MinorThan(time, new StringValue(end.toString())));
        }
    }

    private static Expression bucket(String dialect, Column time, Grain grain) {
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
}
