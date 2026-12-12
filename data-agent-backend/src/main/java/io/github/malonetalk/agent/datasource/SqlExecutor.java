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
package io.github.malonetalk.agent.datasource;

import static io.github.malonetalk.exception.ExceptionResponseMapper.sqlErrorCode;

import io.github.malonetalk.agent.ToolCallContext;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.model.bo.AuthorizedSqlBo;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.service.ChatExecutionService;
import io.github.malonetalk.service.ChatExecutionService.Execution;
import io.github.malonetalk.service.ChatExecutionService.QueryTask;
import io.github.malonetalk.service.SqlJoinValidationService;
import io.github.malonetalk.service.SqlPermissionService;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.select.ParenthesedSelect;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.statement.select.SetOperationList;
import net.sf.jsqlparser.statement.select.WithItem;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@AllArgsConstructor
public class SqlExecutor {

    static final int MAX_ROWS = 200;
    private static final int FETCH_BATCH_ROWS = 128;
    private static final int QUERY_TIMEOUT_SECONDS = 30;

    private final DynamicDataSourceManager dynamicDataSourceManager;
    private final SqlPermissionService sqlPermissions;
    private final SqlJoinValidationService joinValidation;

    public SqlExecution executeDetailed(
            DatasourcePo datasource, String sql, ToolCallContext ctx, int maxRows, long maxBytes) {
        var authorized = authorizeSelect(datasource, sql, ctx.userId());
        String validatedSql = applyRowLimit(authorized.select(), maxRows);

        javax.sql.DataSource ds = dynamicDataSourceManager.getOrCreateDataSource(datasource);

        try (Connection conn = ds.getConnection()) {
            return new SqlExecution(
                    validatedSql,
                    doExecute(conn, validatedSql, datasource, ctx.execution(), maxRows, maxBytes),
                    authorized.authorizedColumns());
        } catch (SQLException e) {
            log.error("SQL execution failed: {}", e.getMessage(), e);
            throw BusinessException.of(
                    sqlErrorCode(e), "SQL execution failed: " + truncate(e.getMessage()), e);
        } catch (IOException e) {
            throw BusinessException.of(
                    ErrorCode.SQL_EXECUTION_FAILED, "Failed to read query result.", e);
        }
    }

    public record SqlExecution(
            String executedSql, QueryResult result, Map<String, Set<String>> authorizedColumns) {}

    static String truncate(String message) {
        if (message == null || message.isBlank()) {
            return "unknown database error";
        }
        return message.length() > 200 ? message.substring(0, 200) + "..." : message;
    }

    public AuthorizedSqlBo authorizeSelect(DatasourcePo datasource, String sql, Integer userId) {
        var authorized = sqlPermissions.authorize(userId, datasource, parseAllowedSelect(sql));
        // Authorization rewrites the AST; validate the original query only after access is checked.
        joinValidation.validate(datasource.getId(), parseAllowedSelect(sql));
        return authorized;
    }

    public AuthorizedSqlBo authorizeSelect(
            DatasourcePo datasource,
            String sql,
            Integer userId,
            Map<String, Set<String>> previousColumns) {
        var authorized =
                sqlPermissions.authorize(
                        userId, datasource, parseAllowedSelect(sql), previousColumns);
        joinValidation.validate(datasource.getId(), parseAllowedSelect(sql));
        return authorized;
    }

    public String validateSelectSql(String sql) {
        parseAllowedSelect(sql);
        return trimTrailingSemicolon(sql);
    }

    String validateAndTransform(String sql) {
        return applyRowLimit(parseAllowedSelect(sql));
    }

    private String applyRowLimit(Select select) {
        return applyRowLimit(select, MAX_ROWS);
    }

    private String applyRowLimit(Select select, int maxRows) {
        String safeSql = select.toString();

        // 多取一行判断是否截断；保留查询原有的 LIMIT/FETCH 语义。
        if (!hasLimit(select)) {
            return "SELECT * FROM (" + safeSql + ") AS _sandbox LIMIT " + (maxRows + 1);
        }
        return safeSql;
    }

    private Select parseAllowedSelect(String sql) {
        if (sql == null || sql.isBlank()) {
            throw BusinessException.of(ErrorCode.BAD_REQUEST, "SQL must not be empty.");
        }

        List<Statement> statements;
        try {
            statements = CCJSqlParserUtil.parseStatements(sql);
        } catch (JSQLParserException e) {
            throw BusinessException.of(
                    ErrorCode.SQL_SYNTAX_UNSUPPORTED, "SQL syntax is invalid or unsupported.", e);
        }

        if (statements.size() != 1) {
            throw BusinessException.of(
                    ErrorCode.SQL_NOT_ALLOWED, "Only one SELECT statement is allowed.");
        }
        Statement stmt = statements.get(0);
        if (!(stmt instanceof Select select)) {
            throw BusinessException.of(
                    ErrorCode.SQL_NOT_ALLOWED,
                    "Only SELECT queries are allowed. Got: "
                            + stmt.getClass().getSimpleName()
                            + ". SQL: "
                            + sql);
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
    private void validateSelectBody(Select select) {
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
                    throw BusinessException.of(
                            ErrorCode.SQL_NOT_ALLOWED, "SELECT INTO is not allowed.");
                }
            } else if (current instanceof SetOperationList setOperationList) {
                setOperationList.getSelects().forEach(pending::push);
            } else if (current instanceof ParenthesedSelect parenthesedSelect) {
                pending.push(parenthesedSelect.getSelect());
            } else {
                throw BusinessException.of(
                        ErrorCode.SQL_SYNTAX_UNSUPPORTED,
                        "Unsupported SELECT type: " + current.getClass().getSimpleName());
            }
        }
    }

    private String trimTrailingSemicolon(String sql) {
        String safeSql = sql.trim();
        if (safeSql.endsWith(";")) {
            return safeSql.substring(0, safeSql.length() - 1).trim();
        }
        return safeSql;
    }

    private boolean hasLimit(Select select) {
        return select.getLimit() != null || select.getFetch() != null;
    }

    private QueryResult doExecute(
            Connection conn,
            String sql,
            DatasourcePo datasource,
            Optional<Execution> execution,
            int maxRows,
            long maxBytes)
            throws SQLException, IOException {
        try (PreparedStatement stmt =
                conn.prepareStatement(
                        sql, ResultSet.TYPE_FORWARD_ONLY, ResultSet.CONCUR_READ_ONLY)) {

            stmt.setQueryTimeout(QUERY_TIMEOUT_SECONDS);
            stmt.setMaxRows(maxRows + 1);
            stmt.setFetchSize(FETCH_BATCH_ROWS);

            return executeStatement(
                    datasource,
                    stmt,
                    execution,
                    task -> {
                        try (ResultSet rs = stmt.executeQuery()) {
                            return mapResultSet(rs, task, maxRows, maxBytes);
                        }
                    });
        }
    }

    public <T> T executeStatement(
            DatasourcePo datasource,
            PreparedStatement statement,
            Optional<Execution> execution,
            SqlAction<T> action)
            throws SQLException, IOException {
        Connection connection = statement.getConnection();
        try (var task = ChatExecutionService.track(execution, statement)) {
            boolean verify = false;
            try {
                task.checkCancelled();
                T result = action.run(task);
                task.checkCancelled();
                return result;
            } catch (SQLException e) {
                var code = sqlErrorCode(e);
                verify = code == ErrorCode.QUERY_TIMEOUT || code == ErrorCode.REQUEST_CANCELLED;
                if (task.cancelled()) throw BusinessException.of(ErrorCode.REQUEST_CANCELLED);
                throw e;
            } finally {
                boolean interrupted = Thread.interrupted();
                try {
                    task.awaitCancellation();
                    interrupted |= Thread.interrupted();
                    statement.close();
                    if (verify || task.cancelled() || interrupted) {
                        // A round trip on this same connection confirms the prior query has exited.
                        try (var probe = connection.createStatement()) {
                            probe.setQueryTimeout(5);
                            probe.execute(
                                    "oracle".equalsIgnoreCase(datasource.getType())
                                            ? "SELECT 1 FROM DUAL"
                                            : "SELECT 1");
                            log.info(
                                    "Database query termination confirmed: datasourceId={}",
                                    datasource.getId());
                        }
                    }
                } catch (SQLException e) {
                    task.unconfirmed();
                    throw BusinessException.of(
                            ErrorCode.SQL_TERMINATION_UNCONFIRMED,
                            ErrorCode.SQL_TERMINATION_UNCONFIRMED.getDefaultMessage(),
                            e);
                } finally {
                    if (interrupted) Thread.currentThread().interrupt();
                }
            }
        }
    }

    @FunctionalInterface
    public interface SqlAction<T> {
        T run(QueryTask task) throws SQLException, IOException;
    }

    private QueryResult mapResultSet(ResultSet rs, QueryTask task, int maxRows, long maxBytes)
            throws SQLException {
        ResultSetMetaData metaData = rs.getMetaData();
        int columnCount = metaData.getColumnCount();

        QueryResult.Builder builder = QueryResult.builder();
        Set<String> labels = new HashSet<>();
        for (int i = 1; i <= columnCount; i++) {
            String label = metaData.getColumnLabel(i);
            if (!labels.add(label)) {
                throw BusinessException.of(
                        ErrorCode.BAD_REQUEST,
                        "Query columns must have unique names. Use SQL aliases.");
            }
            builder.addColumn(label);
        }

        int rowCount = 0;
        boolean truncated = false;
        long estimatedBytes = 0;

        while (rs.next()) {
            task.checkCancelled();
            if (rowCount == maxRows) {
                truncated = true;
                break;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            for (int i = 1; i <= columnCount; i++) {
                row.put(metaData.getColumnLabel(i), rs.getObject(i));
            }
            for (var entry : row.entrySet()) {
                estimatedBytes +=
                        entry.getKey().getBytes(StandardCharsets.UTF_8).length
                                + String.valueOf(entry.getValue())
                                        .getBytes(StandardCharsets.UTF_8)
                                        .length
                                + 8L;
            }
            if (estimatedBytes > maxBytes) {
                throw BusinessException.of(
                        ErrorCode.BAD_REQUEST,
                        "Query result exceeds the configured size limit. Select fewer columns or"
                                + " filter the SQL.");
            }
            builder.addRow(row);
            rowCount++;
        }

        builder.totalRows(rowCount).truncated(truncated);
        return builder.build();
    }
}
