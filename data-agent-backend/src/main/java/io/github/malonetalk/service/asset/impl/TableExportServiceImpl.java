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
package io.github.malonetalk.service.asset.impl;

import static io.github.malonetalk.exception.ExceptionResponseMapper.sqlErrorCode;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.malonetalk.entity.TableExport;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.infrastructure.datasource.DynamicDataSourceManager;
import io.github.malonetalk.infrastructure.execution.ChatExecutionRegistry.Execution;
import io.github.malonetalk.infrastructure.execution.ChatExecutionRegistry.QueryTask;
import io.github.malonetalk.infrastructure.sql.SqlExecutor;
import io.github.malonetalk.mapper.TableExportMapper;
import io.github.malonetalk.model.bo.AccessScope;
import io.github.malonetalk.model.bo.PageResponse;
import io.github.malonetalk.model.bo.TableExportCommandBo;
import io.github.malonetalk.model.bo.TableExportResource;
import io.github.malonetalk.model.bo.TableExportResponse;
import io.github.malonetalk.model.bo.TableExportResultBo;
import io.github.malonetalk.model.converter.JdbcCsvValueConverter;
import io.github.malonetalk.model.dto.TableExportPageQuery;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.service.asset.TableExportService;
import io.github.malonetalk.service.session.SessionOwnershipService;
import io.github.malonetalk.utils.RequestAssertUtils;
import io.github.malonetalk.utils.SemanticUtils;
import java.io.BufferedWriter;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class TableExportServiceImpl implements TableExportService {

    private static final int QUERY_TIMEOUT_SECONDS = 120;
    private static final int MAX_TITLE_LENGTH = 255;
    private static final int MAX_EXPORT_ROWS = 10_000;

    private final TableExportMapper tableExportMapper;
    private final DynamicDataSourceManager dynamicDataSourceManager;
    private final SqlExecutor sqlExecutor;
    private final SessionOwnershipService sessionService;
    private final JdbcCsvValueConverter jdbcCsvValueConverter;

    @Override
    public TableExportResultBo create(TableExportCommandBo command) {
        var context = command.context();
        String sessionId = context.sessionId();
        Integer userId = context.userId();
        DatasourcePo datasource = command.datasource();
        String title = command.title();
        String sql = command.sql();
        Optional<Execution> execution = context.execution();
        String exportSessionId =
                RequestAssertUtils.requireNotBlank(sessionId, "sessionId cannot be blank.");
        RequestAssertUtils.requireNonNull(datasource, "datasource cannot be null.");
        String exportTitle = title == null || title.isBlank() ? "table-export" : title.trim();
        if (exportTitle.length() > MAX_TITLE_LENGTH) {
            exportTitle = exportTitle.substring(0, MAX_TITLE_LENGTH);
        }
        sessionService.requireOwnership(AccessScope.ownedBy(userId), exportSessionId);
        var authorized = sqlExecutor.authorizeSelect(datasource, sql, userId);
        String safeSql = authorized.select().toString();

        String exportId = UUID.randomUUID().toString();
        CsvResult csv = writeCsv(datasource, safeSql, execution);
        TableExport tableExport = new TableExport();
        tableExport.setId(exportId);
        tableExport.setSessionId(exportSessionId);
        tableExport.setTitle(exportTitle);
        tableExport.setRowCount(csv.rowCount());
        tableExport.setCsvContent(csv.content());
        tableExport.setCreateTime(LocalDateTime.now());
        if (tableExportMapper.insert(tableExport) <= 0) {
            throw BusinessErrorBuilder.forType(ErrorType.OPERATION_FAILED)
                    .message("Failed to save table export.")
                    .toException();
        }
        return new TableExportResultBo(
                toResponse(tableExport), safeSql, authorized.authorizedColumns());
    }

    @Override
    public PageResponse<TableExportResponse> getExportPage(
            TableExportPageQuery query, AccessScope scope) {
        String sessionId = SemanticUtils.trimToNull(query.sessionId());
        if (sessionId != null) {
            sessionService.requireOwnership(scope, sessionId);
        }
        int pageNumber = PageResponse.resolvePage(query.page());
        int pageSize = PageResponse.resolvePageSize(query.pageSize());
        IPage<TableExport> page =
                tableExportMapper.selectPage(
                        new Page<>(pageNumber, pageSize), sessionId, scope.userId().orElse(null));
        List<TableExportResponse> responses =
                page.getRecords().stream().map(this::toResponse).toList();
        return PageResponse.of(responses, page.getTotal(), pageNumber, pageSize);
    }

    @Override
    public TableExportResource findDownload(String id, AccessScope scope) {
        TableExport tableExport = requireDownload(id);
        sessionService.requireOwnership(scope, tableExport.getSessionId());
        return new TableExportResource(id + ".csv", tableExport.getCsvContent());
    }

    @Override
    public void deleteById(String id, AccessScope scope) {
        TableExport tableExport = requireExport(id);
        sessionService.requireOwnership(scope, tableExport.getSessionId());
        if (tableExportMapper.deleteById(id) == 0) {
            throw exportNotFound(id);
        }
    }

    private CsvResult writeCsv(DatasourcePo datasource, String sql, Optional<Execution> execution) {
        javax.sql.DataSource dataSource =
                dynamicDataSourceManager.getOrCreateDataSource(datasource);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (Connection conn = dataSource.getConnection();
                PreparedStatement stmt =
                        conn.prepareStatement(
                                sql, ResultSet.TYPE_FORWARD_ONLY, ResultSet.CONCUR_READ_ONLY);
                BufferedWriter writer =
                        new BufferedWriter(
                                new OutputStreamWriter(output, StandardCharsets.UTF_8))) {
            stmt.setQueryTimeout(QUERY_TIMEOUT_SECONDS);
            // Bound buffering; MySQL streaming results cannot be stopped by Statement.cancel().
            stmt.setMaxRows(MAX_EXPORT_ROWS + 1);
            return sqlExecutor.executeStatement(
                    datasource,
                    stmt,
                    execution,
                    task -> {
                        writer.write('\ufeff');
                        int rowCount;
                        try (ResultSet rs = stmt.executeQuery()) {
                            rowCount = writeRows(writer, rs, task);
                        }
                        writer.flush();
                        return new CsvResult(output.toByteArray(), rowCount);
                    });
        } catch (SQLException e) {
            throw BusinessErrorBuilder.forType(ErrorType.defaultFor(sqlErrorCode(e)))
                    .cause(e)
                    .toException();
        } catch (IOException e) {
            throw BusinessErrorBuilder.forType(ErrorType.OPERATION_FAILED)
                    .message("Failed to write export content.")
                    .cause(e)
                    .toException();
        }
    }

    private int writeRows(BufferedWriter writer, ResultSet rs, QueryTask task)
            throws SQLException, IOException {
        ResultSetMetaData metaData = rs.getMetaData();
        int columnCount = metaData.getColumnCount();
        for (int i = 1; i <= columnCount; i++) {
            if (i > 1) {
                writer.write(',');
            }
            writer.write(csvCell(metaData.getColumnLabel(i)));
        }
        writer.newLine();

        int rowCount = 0;
        while (rs.next()) {
            task.checkCancelled();
            if (rowCount >= MAX_EXPORT_ROWS) {
                throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                        .message(
                                "Export result exceeds "
                                        + MAX_EXPORT_ROWS
                                        + " rows. Add filters or LIMIT to reduce it.")
                        .toException();
            }
            for (int i = 1; i <= columnCount; i++) {
                if (i > 1) {
                    writer.write(',');
                }
                writer.write(csvCell(jdbcCsvValueConverter.convert(rs, metaData, i)));
            }
            writer.newLine();
            rowCount++;
        }
        return rowCount;
    }

    private String csvCell(String value) {
        String safeValue = preventFormulaInjection(value);
        if (safeValue.contains(",")
                || safeValue.contains("\"")
                || safeValue.contains("\n")
                || safeValue.contains("\r")) {
            return "\"" + safeValue.replace("\"", "\"\"") + "\"";
        }
        return safeValue;
    }

    private String preventFormulaInjection(String value) {
        if (value.isEmpty()) {
            return value;
        }
        String checkValue = value.stripLeading();
        if (checkValue.isEmpty()) {
            return value;
        }
        char first = checkValue.charAt(0);
        if (first == '=' || first == '+' || first == '-' || first == '@') {
            return "'" + value;
        }
        return value;
    }

    private TableExport requireExport(String id) {
        RequestAssertUtils.requireNotBlank(id, "id cannot be blank.");
        TableExport tableExport = tableExportMapper.selectById(id);
        if (tableExport == null) {
            throw exportNotFound(id);
        }
        return tableExport;
    }

    private TableExport requireDownload(String id) {
        RequestAssertUtils.requireNotBlank(id, "id cannot be blank.");
        TableExport tableExport = tableExportMapper.selectDownloadById(id);
        if (tableExport == null || tableExport.getCsvContent() == null) {
            throw exportNotFound(id);
        }
        return tableExport;
    }

    private TableExportResponse toResponse(TableExport tableExport) {
        return new TableExportResponse(
                tableExport.getId(),
                tableExport.getTitle(),
                tableExport.getRowCount(),
                tableExport.getSessionId(),
                tableExport.getCreateTime());
    }

    private BusinessException exportNotFound(String id) {
        return BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                .message("Table export does not exist: id=" + id)
                .toException();
    }

    private record CsvResult(byte[] content, int rowCount) {}
}
