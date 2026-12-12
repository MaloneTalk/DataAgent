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
package io.github.malonetalk.infrastructure.sql;

import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorType;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.select.ParenthesedSelect;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.statement.select.SetOperationList;
import net.sf.jsqlparser.statement.select.WithItem;

/** SELECT 准入及结果行数限制；只校验语句形状，不替代用户和 JOIN 权限检查。 */
public final class SelectSqlPolicy {
    private SelectSqlPolicy() {}

    static String applyRowLimit(Select select) {
        return applyRowLimit(select, SqlExecutor.MAX_ROWS);
    }

    public static String applyRowLimit(Select select, int maxRows) {
        String safeSql = select.toString();

        // 多取一行判断是否截断；保留查询原有的 LIMIT/FETCH 语义。
        if (!hasLimit(select)) {
            return "SELECT * FROM (" + safeSql + ") AS _sandbox LIMIT " + (maxRows + 1);
        }
        return safeSql;
    }

    public static Select parseAllowedSelect(String sql) {
        if (sql == null || sql.isBlank()) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("SQL must not be empty.")
                    .toException();
        }

        List<Statement> statements;
        try {
            statements = CCJSqlParserUtil.parseStatements(sql);
        } catch (JSQLParserException e) {
            throw BusinessErrorBuilder.forType(ErrorType.SQL_SYNTAX_UNSUPPORTED)
                    .message("SQL syntax is invalid or unsupported.")
                    .cause(e)
                    .toException();
        }

        if (statements.size() != 1) {
            throw BusinessErrorBuilder.forType(ErrorType.SQL_NOT_ALLOWED)
                    .message("Only one SELECT statement is allowed.")
                    .toException();
        }
        Statement stmt = statements.get(0);
        if (!(stmt instanceof Select select)) {
            throw BusinessErrorBuilder.forType(ErrorType.SQL_NOT_ALLOWED)
                    .message(
                            "Only SELECT queries are allowed. Got: "
                                    + stmt.getClass().getSimpleName()
                                    + ". SQL: "
                                    + sql)
                    .toException();
        }

        validateSelectBody(select);
        return select;
    }

    /**
     * Block SELECT ... INTO (MySQL OUTFILE / DUMPFILE / table)
     *
     * @param select the SELECT statement to validate
     * @throws BusinessException if the SELECT statement contains disallowed clauses
     */
    static void validateSelectBody(Select select) {
        Deque<Select> pending = new ArrayDeque<>();
        pending.push(select);
        while (!pending.isEmpty()) {
            Select current = pending.pop();
            if (current.getWithItemsList() != null) {
                current.getWithItemsList().stream()
                        .map(WithItem::getSelect)
                        .filter(Objects::nonNull)
                        .forEach(pending::push);
            }

            if (current instanceof PlainSelect plainSelect) {
                if (plainSelect.getIntoTables() != null || plainSelect.getIntoTempTable() != null) {
                    throw BusinessErrorBuilder.forType(ErrorType.SQL_NOT_ALLOWED)
                            .message("SELECT INTO is not allowed.")
                            .toException();
                }
            } else if (current instanceof SetOperationList setOperationList) {
                setOperationList.getSelects().forEach(pending::push);
            } else if (current instanceof ParenthesedSelect parenthesedSelect) {
                pending.push(parenthesedSelect.getSelect());
            } else {
                throw BusinessErrorBuilder.forType(ErrorType.SQL_SYNTAX_UNSUPPORTED)
                        .message("Unsupported SELECT type: " + current.getClass().getSimpleName())
                        .toException();
            }
        }
    }

    static String trimTrailingSemicolon(String sql) {
        String safeSql = sql.trim();
        if (safeSql.endsWith(";")) {
            return safeSql.substring(0, safeSql.length() - 1).trim();
        }
        return safeSql;
    }

    static boolean hasLimit(Select select) {
        return select.getLimit() != null || select.getFetch() != null;
    }
}
