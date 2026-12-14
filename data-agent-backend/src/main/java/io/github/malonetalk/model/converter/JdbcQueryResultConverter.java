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
package io.github.malonetalk.model.converter;

import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.QueryResult;
import java.nio.charset.StandardCharsets;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** JDBC 结果转业务快照：列名必须唯一，读取受行数、估算字节数和取消信号约束。 */
public final class JdbcQueryResultConverter {
    private JdbcQueryResultConverter() {}

    public static QueryResult read(
            ResultSet rs, Runnable checkCancelled, int maxRows, long maxBytes) throws SQLException {
        var columns = readColumns(rs.getMetaData());
        QueryResult.Builder builder = QueryResult.builder();
        columns.forEach(builder::addColumn);

        int rowCount = 0;
        boolean truncated = false;
        long estimatedBytes = 0;

        while (rs.next()) {
            checkCancelled.run();
            if (rowCount == maxRows) {
                truncated = true;
                break;
            }
            Map<String, Object> row = readRow(rs, columns);
            estimatedBytes += estimatedBytes(row);
            if (estimatedBytes > maxBytes) {
                throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                        .message(
                                "Query result exceeds the configured size limit. Select fewer"
                                        + " columns or filter the SQL.")
                        .toException();
            }
            builder.addRow(row);
            rowCount++;
        }

        builder.totalRows(rowCount).truncated(truncated);
        return builder.build();
    }

    /** 读取结果列名并校验唯一性；快照和流式导出共用同一列名规则。 */
    public static List<String> readColumns(ResultSetMetaData metadata) throws SQLException {
        List<String> columns = new ArrayList<>();
        Set<String> labels = new HashSet<>();
        for (int index = 1; index <= metadata.getColumnCount(); index++) {
            String label = metadata.getColumnLabel(index);
            if (!labels.add(label)) {
                throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                        .message("Query columns must have unique names. Use SQL aliases.")
                        .toException();
            }
            columns.add(label);
        }
        return columns;
    }

    /** 按列顺序读取当前行值，供流式导出避免构造列名到值的 Map。 */
    public static List<Object> readValues(ResultSet result, int columnCount) throws SQLException {
        List<Object> values = new ArrayList<>(columnCount);
        for (int index = 0; index < columnCount; index++) {
            values.add(result.getObject(index + 1));
        }
        return values;
    }

    private static Map<String, Object> readRow(ResultSet result, List<String> columns)
            throws SQLException {
        List<Object> values = readValues(result, columns.size());
        Map<String, Object> row = new LinkedHashMap<>();
        for (int index = 0; index < columns.size(); index++) {
            row.put(columns.get(index), values.get(index));
        }
        return row;
    }

    /** 延续快照的保守估算口径；不在这里改变 JDBC 值类型或做序列化转换。 */
    private static long estimatedBytes(Map<String, Object> row) {
        long bytes = 0;
        for (var entry : row.entrySet()) {
            bytes +=
                    entry.getKey().getBytes(StandardCharsets.UTF_8).length
                            + String.valueOf(entry.getValue())
                                    .getBytes(StandardCharsets.UTF_8)
                                    .length
                            + 8L;
        }
        return bytes;
    }
}
