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
import java.util.stream.Collectors;
import net.sf.jsqlparser.expression.BinaryExpression;
import net.sf.jsqlparser.expression.DoubleValue;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.Function;
import net.sf.jsqlparser.expression.LongValue;
import net.sf.jsqlparser.expression.SignedExpression;
import net.sf.jsqlparser.expression.operators.relational.ParenthesedExpressionList;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.statement.select.AllColumns;

/** 在聚合参数内应用各自的行条件，派生公式只引用已换算的标准值。 */
final class MetricAggregationHelper {
    private static final Set<String> AGGREGATES = Set.of("SUM", "COUNT", "AVG", "MIN", "MAX");
    private final Map<String, MetricInfoBo> definitions;
    private final Map<String, String> conditions;
    private final java.util.function.Function<Expression, String> row;

    MetricAggregationHelper(
            List<MetricInfoBo> metrics,
            Map<String, String> conditions,
            java.util.function.Function<Expression, String> row) {
        var index = new TreeMap<String, MetricInfoBo>(String.CASE_INSENSITIVE_ORDER);
        metrics.forEach(m -> index.put(m.getMetricKey(), m));
        this.definitions = Collections.unmodifiableMap(index);
        this.conditions = Map.copyOf(conditions);
        this.row = row;
    }

    Map<String, String> compile(List<String> roots) {
        // 缓存只在本次展开中共享，独立编译不继承已生成的表达式。
        Map<String, String> cache = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        Map<String, String> outputs = new LinkedHashMap<>();
        for (String key : roots) outputs.put(key, metric(key, cache));
        return outputs;
    }

    private String metric(String key, Map<String, String> cache) {
        if (cache.containsKey(key)) return cache.get(key);
        var metric = definitions.get(key);
        boolean formula = metric.getDefinitionType() == MetricDefinitionType.FORMULA;
        var result =
                render(
                        MetricExpressionHelper.parse(metric.getMeasureExpr()),
                        formula,
                        conditions.getOrDefault(metric.getMetricKey(), ""),
                        cache);
        if (!result.aggregated()) throw invalid("基础指标必须包含聚合函数");
        var multiplier = Optional.ofNullable(metric.getResultMultiplier()).orElse(BigDecimal.ONE);
        String value = result.sql();
        if (multiplier.compareTo(BigDecimal.ONE) != 0)
            value = "(" + value + " * " + multiplier.toPlainString() + ")";
        cache.put(key, value);
        return value;
    }

    /** 聚合属性随子表达式一起返回，不依赖遍历顺序或全局计数。 */
    private record Fragment(String sql, boolean aggregated) {
        Fragment {
            // 即使依赖无环，重复引用也可能导致 SQL 指数增长。
            if (sql.length() > 65536) throw invalid("指标展开过长，请简化口径");
        }
    }

    private Fragment render(
            Expression node, boolean formula, String condition, Map<String, String> cache) {
        if (formula && node instanceof Column c)
            return new Fragment(metric(c.getUnquotedColumnName(), cache), true);
        if (node instanceof LongValue || node instanceof DoubleValue)
            return new Fragment(node.toString(), false);
        if (node instanceof ParenthesedExpressionList<?> list && list.size() == 1) {
            var inner = render(list.get(0), formula, condition, cache);
            return new Fragment("(" + inner.sql() + ")", inner.aggregated());
        }
        if (node instanceof SignedExpression s && (s.getSign() == '+' || s.getSign() == '-')) {
            var inner = render(s.getExpression(), formula, condition, cache);
            return new Fragment("(" + s.getSign() + "(" + inner.sql() + "))", inner.aggregated());
        }
        if (node instanceof BinaryExpression binary
                && Set.of("+", "-", "*", "/").contains(binary.getStringExpression())) {
            var left = render(binary.getLeftExpression(), formula, condition, cache);
            var right = render(binary.getRightExpression(), formula, condition, cache);
            String op = binary.getStringExpression();
            String sql =
                    formula && "/".equals(op)
                            ? "(1.0 * " + left.sql() + " / NULLIF(" + right.sql() + ", 0))"
                            : "(" + left.sql() + " " + op + " " + right.sql() + ")";
            return new Fragment(sql, left.aggregated() || right.aggregated());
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
                String sql =
                        name
                                + "("
                                + args.stream().map(Fragment::sql).collect(Collectors.joining(", "))
                                + ")";
                return new Fragment(sql, args.stream().anyMatch(Fragment::aggregated));
            }
        }
        throw invalid("指标包含暂不支持的聚合表达式");
    }

    private String aggregate(String name, boolean distinct, Expression argument, String condition) {
        String value;
        if (argument instanceof AllColumns) {
            if (!"COUNT".equals(name) || distinct) throw invalid("通配符只支持 COUNT(*)");
            value = condition.isEmpty() ? "*" : "1";
        } else {
            value = row.apply(argument);
        }
        // 不匹配时保留 NULL，COUNT 忽略该行，AVG 不会被补零稀释。
        if (!condition.isEmpty()) value = "CASE WHEN " + condition + " THEN " + value + " END";
        return name + "(" + (distinct ? "DISTINCT " : "") + value + ")";
    }
}
