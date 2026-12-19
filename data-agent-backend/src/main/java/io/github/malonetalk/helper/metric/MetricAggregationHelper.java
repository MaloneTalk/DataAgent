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

import static io.github.malonetalk.helper.metric.MetricSqlCompiler.invalid;

import io.github.malonetalk.enums.MetricDefinitionType;
import io.github.malonetalk.model.bo.MetricInfoBo;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import net.sf.jsqlparser.expression.BinaryExpression;
import net.sf.jsqlparser.expression.CaseExpression;
import net.sf.jsqlparser.expression.DoubleValue;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.Function;
import net.sf.jsqlparser.expression.LongValue;
import net.sf.jsqlparser.expression.SignedExpression;
import net.sf.jsqlparser.expression.WhenClause;
import net.sf.jsqlparser.expression.operators.arithmetic.Division;
import net.sf.jsqlparser.expression.operators.arithmetic.Multiplication;
import net.sf.jsqlparser.expression.operators.arithmetic.Subtraction;
import net.sf.jsqlparser.expression.operators.conditional.AndExpression;
import net.sf.jsqlparser.expression.operators.relational.ParenthesedExpressionList;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.statement.select.AllColumns;

/** 在聚合参数内应用各自的行条件，派生公式只引用已换算的标准值。 */
final class MetricAggregationHelper {
    private static final Set<String> AGGREGATES = Set.of("SUM", "COUNT", "AVG", "MIN", "MAX");
    private final Map<String, MetricInfoBo> definitions;
    private final Map<String, Expression> conditions;
    private final java.util.function.UnaryOperator<Expression> row;

    MetricAggregationHelper(
            List<MetricInfoBo> metrics,
            Map<String, Expression> conditions,
            java.util.function.UnaryOperator<Expression> row) {
        var index = new TreeMap<String, MetricInfoBo>(String.CASE_INSENSITIVE_ORDER);
        metrics.forEach(m -> index.put(m.getMetricKey(), m));
        this.definitions = Collections.unmodifiableMap(index);
        this.conditions = Map.copyOf(conditions);
        this.row = row;
    }

    /** 每个区间独立展开整棵依赖树，去重、倍率和派生公式均在对应区间内计算。 */
    Map<String, Expression> compile(List<String> roots, Optional<Expression> period) {
        Map<String, Expression> cache = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        Map<String, Expression> outputs = new LinkedHashMap<>();
        for (String key : roots) outputs.put(key, metric(key, period, cache));
        return outputs;
    }

    private Expression metric(
            String key, Optional<Expression> period, Map<String, Expression> cache) {
        if (cache.containsKey(key)) return cache.get(key);
        var metric = definitions.get(key);
        var fixed = Optional.ofNullable(conditions.get(metric.getMetricKey()));
        var condition =
                period.map(p -> fixed.<Expression>map(f -> new AndExpression(f, p)).orElse(p))
                        .or(() -> fixed);
        var result =
                render(
                        MetricExpressionHelper.parse(metric.getMeasureExpr()),
                        metric.getDefinitionType() == MetricDefinitionType.FORMULA,
                        condition,
                        cache);
        if (!result.aggregated()) throw invalid("基础指标必须包含聚合函数");
        var multiplier = Optional.ofNullable(metric.getResultMultiplier()).orElse(BigDecimal.ONE);
        Expression value = result.expression();
        if (multiplier.compareTo(BigDecimal.ONE) != 0)
            value = group(new Multiplication(value, new DoubleValue(multiplier.toPlainString())));
        cache.put(key, value);
        return value;
    }

    static Expression growth(Expression current, Expression previous) {
        return new Subtraction(ratio(current, previous), new LongValue(1));
    }

    /** 乘以小数避免整数除法，比较期缺失或为零时保留 NULL。 */
    private static Expression ratio(Expression left, Expression right) {
        return group(
                new Division(
                        new Multiplication(new DoubleValue("1.0"), left),
                        new Function("NULLIF", right, new LongValue(0))));
    }

    private static Expression group(Expression expression) {
        return new ParenthesedExpressionList<>(expression);
    }

    private record Fragment(Expression expression, boolean aggregated) {
        Fragment {
            // 依赖即使无环，重复引用仍可能指数展开。逐层限制，避免最终序列化时失控。
            if (expression.toString().length() > 65536) throw invalid("指标展开过长，请简化口径");
        }
    }

    private Fragment render(
            Expression node,
            boolean formula,
            Optional<Expression> condition,
            Map<String, Expression> cache) {
        if (formula && node instanceof Column c)
            return new Fragment(metric(c.getUnquotedColumnName(), condition, cache), true);
        if (node instanceof LongValue || node instanceof DoubleValue)
            return new Fragment(node, false);
        if (node instanceof ParenthesedExpressionList<?> list && list.size() == 1) {
            var inner = render(list.get(0), formula, condition, cache);
            return new Fragment(group(inner.expression()), inner.aggregated());
        }
        if (node instanceof SignedExpression s && (s.getSign() == '+' || s.getSign() == '-')) {
            var inner = render(s.getExpression(), formula, condition, cache);
            return new Fragment(
                    group(new SignedExpression(s.getSign(), group(inner.expression()))),
                    inner.aggregated());
        }
        if (node instanceof BinaryExpression binary
                && Set.of("+", "-", "*", "/").contains(binary.getStringExpression())) {
            var left = render(binary.getLeftExpression(), formula, condition, cache);
            var right = render(binary.getRightExpression(), formula, condition, cache);
            boolean aggregated = left.aggregated() || right.aggregated();
            if (formula && binary instanceof Division)
                return new Fragment(ratio(left.expression(), right.expression()), aggregated);
            binary.setLeftExpression(left.expression());
            binary.setRightExpression(right.expression());
            return new Fragment(group(binary), aggregated);
        }
        if (!formula
                && node instanceof Function f
                && f.getParameters() != null
                && !f.isUnique()
                && f.getExtraKeyword() == null
                && f.getNullHandling() == null
                && f.getNamedParameters() == null
                && f.getOrderByElements() == null) {
            String name = f.getName().toUpperCase(Locale.ROOT);
            if (AGGREGATES.contains(name) && f.getParameters().size() == 1)
                return new Fragment(
                        aggregate(name, f.isDistinct(), f.getParameters().get(0), condition), true);
            if (!f.isDistinct()
                    && Set.of("NULLIF", "COALESCE", "IFNULL", "ROUND", "ABS").contains(name)) {
                var args =
                        f.getParameters().stream()
                                .map(arg -> render(arg, false, condition, cache))
                                .toList();
                return new Fragment(
                        new Function(
                                name,
                                args.stream().map(Fragment::expression).toArray(Expression[]::new)),
                        args.stream().anyMatch(Fragment::aggregated));
            }
        }
        throw invalid("指标包含暂不支持的聚合表达式");
    }

    private Expression aggregate(
            String name, boolean distinct, Expression argument, Optional<Expression> condition) {
        Expression value;
        if (argument instanceof AllColumns) {
            if (!"COUNT".equals(name) || distinct) throw invalid("通配符只支持 COUNT(*)");
            value = condition.isPresent() ? new LongValue(1) : argument;
        } else {
            value = row.apply(argument);
        }
        // CASE 不设 ELSE，避免把未命中的数据当作 0 稀释平均值。
        if (condition.isPresent())
            value = new CaseExpression().withWhenClauses(new WhenClause(condition.get(), value));
        return new Function(name, value).withDistinct(distinct);
    }
}
