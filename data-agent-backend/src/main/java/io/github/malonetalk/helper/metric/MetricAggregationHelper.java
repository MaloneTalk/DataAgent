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

import io.github.malonetalk.enums.MetricDefinitionType;
import io.github.malonetalk.model.bo.MetricInfoBo;
import java.math.BigDecimal;
import java.util.Collections;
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
    private static final Set<String> WRAPPERS =
            Set.of("NULLIF", "COALESCE", "IFNULL", "ROUND", "ABS");
    private static final Set<String> OPERATORS = Set.of("+", "-", "*", "/");
    private static final int MAX_FRAGMENT_LENGTH = 65_536;
    // 用两个单字符占位值计算除法保护的固定开销，避免在计长逻辑中再维护一份 SQL 模板。
    private static final int RATIO_OVERHEAD =
            ratio(new LongValue(1), new LongValue(1)).toString().length() - 2;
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

    /** 按需展开根指标。依赖只在本区间内复用，避免跨期混用行条件。 */
    java.util.function.Function<String, Fragment> forPeriod(Optional<Expression> period) {
        Map<String, Fragment> cache = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        return key -> metric(key, period, cache);
    }

    private Fragment metric(String key, Optional<Expression> period, Map<String, Fragment> cache) {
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
        if (multiplier.compareTo(BigDecimal.ONE) != 0) {
            var factor = new DoubleValue(multiplier.toPlainString());
            result =
                    new Fragment(
                            group(new Multiplication(result.expression(), factor)),
                            true,
                            result.length() + factor.toString().length() + 5);
        }
        cache.put(key, result);
        return result;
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

    /** 叶节点仅计长一次。父节点累加展开长度，重复引用计入每次出现的成本，不再序列化子树。 */
    record Fragment(Expression expression, boolean aggregated, int length) {
        Fragment(Expression leaf, boolean aggregated) {
            this(leaf, aggregated, leaf.toString().length());
        }

        Fragment {
            if (length > MAX_FRAGMENT_LENGTH) throw invalid("指标展开过长，请简化口径");
        }
    }

    private Fragment render(
            Expression node,
            boolean formula,
            Optional<Expression> condition,
            Map<String, Fragment> cache) {
        if (formula && node instanceof Column c)
            return metric(c.getUnquotedColumnName(), condition, cache);
        if (node instanceof LongValue || node instanceof DoubleValue)
            return new Fragment(node, false);
        if (node instanceof ParenthesedExpressionList<?> list && list.size() == 1) {
            var inner = render(list.get(0), formula, condition, cache);
            return new Fragment(group(inner.expression()), inner.aggregated(), inner.length() + 2);
        }
        if (node instanceof SignedExpression s && (s.getSign() == '+' || s.getSign() == '-')) {
            var inner = render(s.getExpression(), formula, condition, cache);
            return new Fragment(
                    group(new SignedExpression(s.getSign(), group(inner.expression()))),
                    inner.aggregated(),
                    inner.length() + 5);
        }
        if (node instanceof BinaryExpression binary
                && OPERATORS.contains(binary.getStringExpression())) {
            var left = render(binary.getLeftExpression(), formula, condition, cache);
            var right = render(binary.getRightExpression(), formula, condition, cache);
            boolean aggregated = left.aggregated() || right.aggregated();
            int length = left.length() + right.length();
            if (formula && binary instanceof Division)
                return new Fragment(
                        ratio(left.expression(), right.expression()),
                        aggregated,
                        length + RATIO_OVERHEAD);
            binary.setLeftExpression(left.expression());
            binary.setRightExpression(right.expression());
            return new Fragment(group(binary), aggregated, length + 5);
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
            if (!f.isDistinct() && WRAPPERS.contains(name)) {
                var args =
                        f.getParameters().stream()
                                .map(arg -> render(arg, false, condition, cache))
                                .toList();
                return new Fragment(
                        new Function(
                                name,
                                args.stream().map(Fragment::expression).toArray(Expression[]::new)),
                        args.stream().anyMatch(Fragment::aggregated),
                        name.length()
                                + 2
                                + Math.max(0, args.size() - 1) * 2
                                + args.stream().mapToInt(Fragment::length).sum());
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
