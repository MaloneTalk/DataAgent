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

import static io.github.malonetalk.exception.ExceptionResponseMapper.sqlErrorCode;
import static io.github.malonetalk.infrastructure.sql.SelectSqlPolicy.applyRowLimit;
import static io.github.malonetalk.infrastructure.sql.SelectSqlPolicy.parseAllowedSelect;
import static io.github.malonetalk.infrastructure.sql.SelectSqlPolicy.trimTrailingSemicolon;

import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.infrastructure.datasource.DataSourceType;
import io.github.malonetalk.infrastructure.datasource.DynamicDataSourceManager;
import io.github.malonetalk.infrastructure.execution.ChatExecutionRegistry;
import io.github.malonetalk.model.bo.QueryResult;
import io.github.malonetalk.model.converter.JdbcQueryResultConverter;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.spi.ExecutionHandle;
import io.github.malonetalk.spi.ExecutionHandle.QueryHandle;
import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@AllArgsConstructor
public class SqlExecutor {

    static final int MAX_ROWS = 200;
    private static final int FETCH_BATCH_ROWS = 128;
    private static final int QUERY_TIMEOUT_SECONDS = 30;

    private final DynamicDataSourceManager dynamicDataSourceManager;

    public QueryResult execute(
            DatasourcePo datasource,
            String validatedSql,
            Optional<ExecutionHandle> execution,
            int maxRows,
            long maxBytes) {
        javax.sql.DataSource ds = dynamicDataSourceManager.getOrCreateDataSource(datasource);

        try (Connection conn = ds.getConnection()) {
            return doExecute(conn, validatedSql, datasource, execution, maxRows, maxBytes);
        } catch (SQLException e) {
            throw BusinessErrorBuilder.forType(ErrorType.defaultFor(sqlErrorCode(e)))
                    .message("SQL execution failed: " + truncate(e.getMessage()))
                    .cause(e)
                    .toException();
        } catch (IOException e) {
            throw BusinessErrorBuilder.forType(ErrorType.SQL_EXECUTION_FAILED)
                    .message("Failed to read query result.")
                    .cause(e)
                    .toException();
        }
    }

    static String truncate(String message) {
        if (message == null || message.isBlank()) {
            return "unknown database error";
        }
        return message.length() > 200 ? message.substring(0, 200) + "..." : message;
    }

    public void stream(
            DatasourcePo datasource,
            String validatedSql,
            Optional<ExecutionHandle> execution,
            int maxRows,
            int chunkRows,
            int timeoutSeconds,
            SqlRowChunkConsumer consumer) {
        javax.sql.DataSource ds = dynamicDataSourceManager.getOrCreateDataSource(datasource);
        try (Connection conn = ds.getConnection()) {
            doStream(
                    conn,
                    validatedSql,
                    datasource,
                    execution,
                    maxRows,
                    chunkRows,
                    timeoutSeconds,
                    consumer);
        } catch (SQLException e) {
            throw BusinessErrorBuilder.forType(ErrorType.defaultFor(sqlErrorCode(e)))
                    .message("SQL execution failed: " + truncate(e.getMessage()))
                    .cause(e)
                    .toException();
        } catch (IOException e) {
            throw BusinessErrorBuilder.forType(ErrorType.SQL_EXECUTION_FAILED)
                    .message("Failed to read query result.")
                    .cause(e)
                    .toException();
        }
    }

    public String validateSelectSql(String sql) {
        parseAllowedSelect(sql);
        return trimTrailingSemicolon(sql);
    }

    String validateAndTransform(String sql) {
        return applyRowLimit(parseAllowedSelect(sql), MAX_ROWS);
    }

    private QueryResult doExecute(
            Connection conn,
            String sql,
            DatasourcePo datasource,
            Optional<ExecutionHandle> execution,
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
                            return JdbcQueryResultConverter.read(
                                    rs, task::checkCancelled, maxRows, maxBytes);
                        }
                    });
        }
    }

    private void doStream(
            Connection conn,
            String sql,
            DatasourcePo datasource,
            Optional<ExecutionHandle> execution,
            int maxRows,
            int chunkRows,
            int timeoutSeconds,
            SqlRowChunkConsumer consumer)
            throws SQLException, IOException {
        try (PreparedStatement stmt =
                conn.prepareStatement(
                        sql, ResultSet.TYPE_FORWARD_ONLY, ResultSet.CONCUR_READ_ONLY)) {
            stmt.setQueryTimeout(timeoutSeconds);
            stmt.setMaxRows(maxRows + 1);
            // MySQL Connector/J 需要 MIN_VALUE 才逐行流式读取；其他驱动按批次 fetchSize 控制。
            if (DataSourceType.fromCode(datasource.getType())
                    .filter(DataSourceType.MYSQL::equals)
                    .isPresent()) {
                stmt.setFetchSize(Integer.MIN_VALUE);
            } else {
                stmt.setFetchSize(chunkRows);
            }
            executeStatement(
                    datasource,
                    stmt,
                    execution,
                    task -> {
                        try (ResultSet rs = stmt.executeQuery()) {
                            List<String> columns =
                                    JdbcQueryResultConverter.readColumns(rs.getMetaData());
                            consumer.accept(columns, List.of());
                            List<List<Object>> batch = new ArrayList<>(chunkRows);
                            int rowCount = 0;
                            while (rs.next()) {
                                task.checkCancelled();
                                if (rowCount >= maxRows) {
                                    throw BusinessErrorBuilder.forType(
                                                    ErrorType.RESULT_LIMIT_EXCEEDED)
                                            .message(
                                                    "Export result exceeds the configured row"
                                                        + " limit. Filter or aggregate the SQL.")
                                            .toException();
                                }
                                batch.add(JdbcQueryResultConverter.readValues(rs, columns.size()));
                                rowCount++;
                                if (batch.size() >= chunkRows) {
                                    consumer.accept(columns, batch);
                                    batch = new ArrayList<>(chunkRows);
                                    task.checkCancelled();
                                }
                            }
                            if (!batch.isEmpty()) {
                                consumer.accept(columns, batch);
                            }
                            task.checkCancelled();
                            return null;
                        }
                    });
        }
    }

    public <T> T executeStatement(
            DatasourcePo datasource,
            PreparedStatement statement,
            Optional<ExecutionHandle> execution,
            SqlAction<T> action)
            throws SQLException, IOException {
        Connection connection = statement.getConnection();
        try (var task = ChatExecutionRegistry.track(execution, statement)) {
            boolean verify = false;
            try {
                task.checkCancelled();
                T result = action.run(task);
                task.checkCancelled();
                return result;
            } catch (SQLException e) {
                var code = sqlErrorCode(e);
                verify = code == ErrorCode.QUERY_TIMEOUT || code == ErrorCode.REQUEST_CANCELLED;
                if (task.cancelled())
                    throw BusinessErrorBuilder.forType(ErrorType.REQUEST_CANCELLED).toException();
                throw e;
            } finally {
                finishStatement(connection, statement, task, datasource, verify);
            }
        }
    }

    /** 等待取消结束并确认同连接可用，最后恢复线程中断标志。失败时不能宣称查询已停止。 */
    private void finishStatement(
            Connection connection,
            PreparedStatement statement,
            QueryHandle task,
            DatasourcePo datasource,
            boolean verify) {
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
            throw BusinessErrorBuilder.forType(ErrorType.SQL_TERMINATION_UNCONFIRMED)
                    .cause(e)
                    .toException();
        } finally {
            if (interrupted) Thread.currentThread().interrupt();
        }
    }

    @FunctionalInterface
    public interface SqlAction<T> {
        T run(QueryHandle task) throws SQLException, IOException;
    }
}
