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
package io.github.malonetalk.service.sql.impl;

import io.github.malonetalk.helper.sql.SqlExpressionHelper;
import net.sf.jsqlparser.statement.select.Limit;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.Select;

/** 授权与 JOIN 检查共用的子表达式遍历，避免遗漏分页、排序和分组中的子查询。 */
final class SqlSelectExpressions {
    private SqlSelectExpressions() {}

    static void inspectPagination(Select select, SqlExpressionHelper expressions) {
        inspectLimit(select.getLimit(), expressions);
        inspectLimit(select.getLimitBy(), expressions);
        if (select.getOffset() != null) expressions.inspect(select.getOffset().getOffset());
        if (select.getFetch() != null) expressions.inspect(select.getFetch().getExpression());
    }

    static void inspectOrdering(Select select, SqlExpressionHelper ordering) {
        if (select.getOrderByElements() != null) {
            select.getOrderByElements().forEach(order -> ordering.inspect(order.getExpression()));
        }
    }

    static void inspectGrouping(PlainSelect select, SqlExpressionHelper expressions) {
        expressions.inspect(select.getHaving());
        if (select.getGroupBy() == null) return;
        expressions.inspect(select.getGroupBy().getGroupByExpressionList());
        if (select.getGroupBy().getGroupingSets() != null) {
            select.getGroupBy().getGroupingSets().forEach(expressions::inspect);
        }
    }

    private static void inspectLimit(Limit limit, SqlExpressionHelper expressions) {
        if (limit == null) return;
        expressions.inspect(limit.getOffset());
        expressions.inspect(limit.getRowCount());
        expressions.inspect(limit.getByExpressions());
    }
}
