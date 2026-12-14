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
package io.github.malonetalk.service.sql.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.PreparedSqlQueryBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.properties.ResultSnapshotProperties;
import io.github.malonetalk.service.sql.SqlExecutionService;
import io.github.malonetalk.service.sql.SqlExportService;
import io.github.malonetalk.utils.LogValueUtils;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class SqlExportServiceImpl implements SqlExportService {
    private final SqlExecutionService sqlExecution;
    private final ResultSnapshotProperties properties;
    private final ObjectMapper objectMapper;

    @Override
    public void stream(PreparedSqlQueryBo query, ToolCallContext context, OutputStream output) {
        long startedAt = System.nanoTime();
        NdjsonStreamWriter writer =
                new NdjsonStreamWriter(objectMapper, output, properties.getExportMaxBytes());
        sqlExecution.streamAuthorized(
                query.datasource(),
                query.authorizedSql(),
                context,
                properties.getExportMaxRows(),
                properties.getExportChunkRows(),
                properties.getExportTimeoutSeconds(),
                (columns, rows) -> {
                    if (!writer.metaWritten()) {
                        writer.writeMeta(columns);
                    }
                    if (!rows.isEmpty()) {
                        writer.writeRows(convertRows(rows));
                    }
                });
        if (!writer.metaWritten()) {
            writer.writeMeta(List.of());
        }
        writer.writeEnd();
        log.info(
                "operation=agent.sql.export outcome=completed userId={} sessionId={}"
                        + " datasourceId={} rowCount={} bytes={} durationMs={}",
                LogValueUtils.identifier(context.userId()),
                LogValueUtils.identifier(context.sessionId()),
                LogValueUtils.identifier(query.datasource().getId()),
                writer.rowCount(),
                writer.writtenBytes(),
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt));
    }

    private List<List<Object>> convertRows(List<List<Object>> rows) {
        List<List<Object>> converted = new ArrayList<>(rows.size());
        for (List<Object> row : rows) {
            List<Object> values = new ArrayList<>(row.size());
            for (Object value : row) {
                values.add(exportValue(value));
            }
            converted.add(values);
        }
        return converted;
    }

    /** 数字和日期等转为字符串，避免 CLI JavaScript 解析大整数/高精度小数时丢失精度。 */
    private Object exportValue(Object value) {
        if (value == null || value instanceof String || value instanceof Boolean) {
            return value;
        }
        if (value instanceof byte[] bytes) {
            return "0x" + HexFormat.of().formatHex(bytes);
        }
        return value.toString();
    }

    private static final class NdjsonStreamWriter {
        private final ObjectMapper objectMapper;
        private final OutputStream output;
        private final long maxBytes;
        private long writtenBytes;
        private int rowCount;
        private boolean metaWritten;

        private NdjsonStreamWriter(ObjectMapper objectMapper, OutputStream output, long maxBytes) {
            this.objectMapper = objectMapper;
            this.output = output;
            this.maxBytes = maxBytes;
        }

        private boolean metaWritten() {
            return metaWritten;
        }

        private int rowCount() {
            return rowCount;
        }

        private long writtenBytes() {
            return writtenBytes;
        }

        private void writeMeta(List<String> columns) {
            Map<String, Object> frame = new LinkedHashMap<>();
            frame.put("type", "meta");
            frame.put("columns", columns);
            writeFrame(frame);
            metaWritten = true;
        }

        private void writeRows(List<List<Object>> rows) {
            Map<String, Object> frame = new LinkedHashMap<>();
            frame.put("type", "rows");
            frame.put("rows", rows);
            writeFrame(frame);
            rowCount += rows.size();
        }

        private void writeEnd() {
            Map<String, Object> frame = new LinkedHashMap<>();
            frame.put("type", "end");
            frame.put("rowCount", rowCount);
            writeFrame(frame);
        }

        private void writeFrame(Map<String, Object> frame) {
            byte[] payload;
            try {
                payload = objectMapper.writeValueAsBytes(frame);
            } catch (IOException exception) {
                throw BusinessErrorBuilder.forType(ErrorType.OPERATION_FAILED)
                        .message("Failed to serialize export result.")
                        .cause(exception)
                        .toException();
            }
            long nextBytes = writtenBytes + payload.length + 1L;
            if (nextBytes > maxBytes) {
                throw BusinessErrorBuilder.forType(ErrorType.RESULT_LIMIT_EXCEEDED)
                        .message(
                                "Export result exceeds the configured size limit ("
                                        + maxBytes
                                        + " bytes). Filter or select fewer columns.")
                        .toException();
            }
            try {
                output.write(payload);
                output.write('\n');
                output.flush();
            } catch (IOException exception) {
                // 客户端断连或中途关闭响应流属于可预期的流式取消，不按服务端故障记录 ERROR 堆栈。
                throw BusinessErrorBuilder.forType(ErrorType.REQUEST_CANCELLED)
                        .message("Export stream was interrupted by the client.")
                        .cause(exception)
                        .toException();
            }
            writtenBytes = nextBytes;
        }
    }
}
