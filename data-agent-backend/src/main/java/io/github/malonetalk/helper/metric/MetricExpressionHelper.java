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
import static io.github.malonetalk.helper.sql.SqlExpressionHelper.hasDatabaseQualifier;
import static io.github.malonetalk.utils.SemanticUtils.normalizeIdentifier;

import java.util.LinkedHashSet;
import java.util.Set;
import net.sf.jsqlparser.expression.BinaryExpression;
import net.sf.jsqlparser.expression.DoubleValue;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.LongValue;
import net.sf.jsqlparser.expression.SignedExpression;
import net.sf.jsqlparser.expression.operators.arithmetic.Addition;
import net.sf.jsqlparser.expression.operators.arithmetic.Division;
import net.sf.jsqlparser.expression.operators.arithmetic.Multiplication;
import net.sf.jsqlparser.expression.operators.arithmetic.Subtraction;
import net.sf.jsqlparser.expression.operators.relational.ParenthesedExpressionList;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.schema.Column;

/** 指标表达式解析与派生公式校验，限定可接受的指标引用和运算。 */
public final class MetricExpressionHelper {
    private MetricExpressionHelper() {}

    /** 校验完整公式，按首次出现的顺序返回引用的指标，保持依赖快照顺序稳定。 */
    public static Set<String> dependencies(String text) {
        Set<String> keys = new LinkedHashSet<>();
        collectDependencies(parse(text), keys);
        return keys;
    }

    /** 解析不超过 4000 字符的指标表达式；空内容或语法错误转换为参数错误。 */
    public static Expression parse(String text) {
        if (text == null || text.isBlank() || text.length() > 4000) {
            throw invalid("表达式不能为空且不能超过4000字符");
        }
        try {
            return CCJSqlParserUtil.parseExpression(text, false);
        } catch (Exception exception) {
            throw invalid("表达式语法无效");
        }
    }

    private static void collectDependencies(Expression expression, Set<String> keys) {
        if (expression instanceof LongValue || expression instanceof DoubleValue) return;
        if (expression instanceof Column column) {
            var table = column.getTable();
            if (table == null
                    || !"metric".equals(normalizeIdentifier(table.getName()))
                    || hasDatabaseQualifier(table)) {
                throw invalid("派生公式请使用 metric.key 引用指标，不允许跨库引用");
            }
            keys.add(column.getUnquotedColumnName());
        } else if (expression instanceof ParenthesedExpressionList<?> list && list.size() == 1) {
            collectDependencies(list.get(0), keys);
        } else if (expression instanceof SignedExpression signed
                && (signed.getSign() == '+' || signed.getSign() == '-')) {
            collectDependencies(signed.getExpression(), keys);
        } else if (expression instanceof BinaryExpression binary
                && (binary instanceof Addition
                        || binary instanceof Subtraction
                        || binary instanceof Multiplication
                        || binary instanceof Division)) {
            collectDependencies(binary.getLeftExpression(), keys);
            collectDependencies(binary.getRightExpression(), keys);
        } else {
            throw invalid("派生公式只支持 metric.key、数字、四则运算与括号");
        }
    }
}
