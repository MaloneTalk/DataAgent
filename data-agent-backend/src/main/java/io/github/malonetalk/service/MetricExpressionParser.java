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
package io.github.malonetalk.service;

import static io.github.malonetalk.utils.SemanticUtils.normalizeIdentifier;

import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorCode;
import java.util.function.Consumer;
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

/** Parses definitions and validates the small metric-reference formula language. */
public final class MetricExpressionParser {
    private MetricExpressionParser() {}

    public static void formula(String text, Consumer<Column> references) {
        formula(parse(text), references);
    }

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

    private static void formula(Expression expression, Consumer<Column> references) {
        if (expression instanceof LongValue || expression instanceof DoubleValue) return;
        if (expression instanceof Column column) {
            var table = column.getTable();
            if (table == null
                    || !"metric".equals(normalizeIdentifier(table.getName()))
                    || table.getSchemaName() != null
                    || table.getDatabase() != null
                            && table.getDatabase().getDatabaseName() != null) {
                throw invalid("派生公式请使用 metric.key 引用指标，不允许跨库引用");
            }
            references.accept(column);
        } else if (expression instanceof ParenthesedExpressionList<?> list && list.size() == 1) {
            formula(list.get(0), references);
        } else if (expression instanceof SignedExpression signed
                && (signed.getSign() == '+' || signed.getSign() == '-')) {
            formula(signed.getExpression(), references);
        } else if (expression instanceof BinaryExpression binary
                && (binary instanceof Addition
                        || binary instanceof Subtraction
                        || binary instanceof Multiplication
                        || binary instanceof Division)) {
            formula(binary.getLeftExpression(), references);
            formula(binary.getRightExpression(), references);
        } else {
            throw invalid("派生公式只支持 metric.key、数字、四则运算与括号");
        }
    }

    static BusinessException invalid(String message) {
        return BusinessException.of(ErrorCode.BAD_REQUEST, message);
    }
}
