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
package io.github.malonetalk.service.csv.impl;

import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.helper.csv.CsvTableSqlHelper;
import io.github.malonetalk.infrastructure.datasource.DataSourceType;
import io.github.malonetalk.model.converter.CsvImportConverter;
import io.github.malonetalk.model.converter.CsvSchemaConverter;
import io.github.malonetalk.model.dto.CsvColumnDto;
import io.github.malonetalk.model.po.CsvImportPo;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.properties.CsvImportProperties;
import io.github.malonetalk.service.csv.CsvFileService;
import io.github.malonetalk.service.csv.CsvTableImportService;
import io.github.malonetalk.utils.CsvPhysicalNameUtils;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.function.LongConsumer;
import java.util.function.Predicate;
import lombok.RequiredArgsConstructor;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CsvTableImportServiceImpl implements CsvTableImportService {
    private static final int MAX_IMPORT_ROWS = 100000;
    private static final int MAX_BATCH_ROWS = 1000;
    private static final long MAX_BATCH_BYTES = 1024 * 1024;

    private final CsvImportProperties config;
    private final CsvFileService files;
    private final CsvSchemaConverter converter;
    private final CsvImportConverter importConverter;
    private final CsvTableSqlHelper sql;

    @Override
    public long importTable(CsvImportPo task, DatasourcePo datasource, LongConsumer progress)
            throws Exception {
        if (!datasource.getId().equals(task.getDatasourceId()))
            throw BusinessErrorBuilder.forType(ErrorType.CSV_TASK_DATASOURCE_MISMATCH)
                    .message("任务不属于当前 CSV 数据源。")
                    .toException();
        files.verify(task.getId(), task.getFileSha256());
        List<CsvColumnDto> columns = importConverter.columns(task.getColumnsJson());
        converter.validate(columns, columns.size());
        try (Connection connection = connect(datasource)) {
            progress.accept(0);
            createTable(connection, task, columns);
            connection.setAutoCommit(false);
            try {
                long count = writeRows(connection, task, columns, progress);
                connection.commit();
                return count;
            } catch (Exception e) {
                connection.rollback();
                throw e;
            }
        }
    }

    private Connection connect(DatasourcePo datasource) throws Exception {
        if (!config.getWriterUrl().startsWith(DataSourceType.MYSQL.getUrlPrefix())
                || config.getWriterUsername().isBlank())
            throw BusinessErrorBuilder.forType(ErrorType.CSV_NOT_CONFIGURED)
                    .message("请先配置 CSV 导入库的写入连接和账号。")
                    .toException();
        Properties properties = new Properties();
        properties.setProperty("user", config.getWriterUsername());
        properties.setProperty("password", config.getWriterPassword());
        properties.setProperty("connectTimeout", "10000");
        properties.setProperty("socketTimeout", "30000");
        properties.setProperty("rewriteBatchedStatements", "true");
        properties.setProperty("characterEncoding", "UTF-8");
        Connection connection = DriverManager.getConnection(config.getWriterUrl(), properties);
        try {
            if (!datasource.getDatabaseName().equals(connection.getCatalog()))
                throw BusinessErrorBuilder.forType(ErrorType.CSV_NOT_CONFIGURED)
                        .message("CSV 写入连接与分析数据源必须使用同一个数据库。")
                        .toException();
            try (var statement = connection.createStatement()) {
                statement.setQueryTimeout(30);
                statement.execute(
                        "SET SESSION sql_mode ="
                            + " 'STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION'");
            }
            return connection;
        } catch (Exception e) {
            connection.close();
            throw e;
        }
    }

    private void createTable(Connection connection, CsvImportPo task, List<CsvColumnDto> columns)
            throws Exception {
        try (var statement = connection.createStatement()) {
            statement.setQueryTimeout(30);
            statement.execute(sql.buildCreateTableSql(task, columns));
        }
    }

    private long writeRows(
            Connection connection,
            CsvImportPo task,
            List<CsvColumnDto> columns,
            LongConsumer progress)
            throws Exception {
        var options = importConverter.options(task.getParseOptionsJson());
        try (CSVParser parser = files.open(task.getId(), options);
                PreparedStatement statement =
                        connection.prepareStatement(sql.buildInsertSql(task, columns))) {
            statement.setQueryTimeout(30);
            long count = 0;
            int batchRows = 0;
            long batchBytes = 0;
            for (CSVRecord record : parser) {
                long bytes = files.validateAndMeasure(record, columns.size());
                if (record.getRecordNumber() == 1 && options.header()) continue;
                if (++count > MAX_IMPORT_ROWS)
                    throw BusinessErrorBuilder.forType(ErrorType.CSV_FILE_INVALID)
                            .message("CSV 最多允许 " + MAX_IMPORT_ROWS + " 条数据记录。")
                            .toException();
                task.setProcessedRows(count);
                if (batchRows > 0 && batchBytes + bytes > MAX_BATCH_BYTES) {
                    flush(connection, statement, count - 1, progress);
                    batchRows = 0;
                    batchBytes = 0;
                }
                bind(statement, record, columns, options.emptyAsNull());
                statement.addBatch();
                batchRows++;
                batchBytes += bytes;
                if (batchRows == MAX_BATCH_ROWS) {
                    flush(connection, statement, count, progress);
                    batchRows = 0;
                    batchBytes = 0;
                }
            }
            if (count == 0)
                throw BusinessErrorBuilder.forType(ErrorType.CSV_FILE_INVALID)
                        .message("CSV 没有数据记录。")
                        .toException();
            if (batchRows > 0) flush(connection, statement, count, progress);
            return count;
        }
    }

    private void bind(
            PreparedStatement statement,
            CSVRecord record,
            List<CsvColumnDto> columns,
            boolean emptyAsNull)
            throws Exception {
        for (CsvColumnDto column : columns) {
            try {
                statement.setObject(
                        column.index() + 1,
                        converter
                                .value(record.get(column.index()), column, emptyAsNull)
                                .orElse(null));
            } catch (RuntimeException e) {
                // Do not include cell contents in errors: uploads may contain sensitive values.
                throw BusinessErrorBuilder.forType(ErrorType.CSV_SCHEMA_INVALID)
                        .message(
                                "第 "
                                        + record.getRecordNumber()
                                        + " 条记录，第 "
                                        + (column.index() + 1)
                                        + " 列不能转换为 "
                                        + converter.sqlType(column)
                                        + "，请调整字段类型后重新导入。")
                        .toException();
            }
        }
    }

    private void flush(
            Connection connection, PreparedStatement statement, long count, LongConsumer progress)
            throws Exception {
        statement.executeBatch();
        statement.clearBatch();
        // Batches commit independently; failure recovery drops the whole attempt's table.
        // The outer rollback only covers the current, uncommitted batch.
        connection.commit();
        progress.accept(count);
    }

    @Override
    public void drop(CsvImportPo task, DatasourcePo datasource) throws Exception {
        if (!datasource.getId().equals(task.getDatasourceId()))
            throw BusinessErrorBuilder.forType(ErrorType.CSV_TASK_DATASOURCE_MISMATCH)
                    .message("任务不属于当前 CSV 数据源。")
                    .toException();
        try (Connection connection = connect(datasource);
                var statement = connection.createStatement()) {
            statement.setQueryTimeout(30);
            statement.execute(sql.buildDropTableSql(task));
        }
    }

    @Override
    public void dropOrphanTables(DatasourcePo datasource, Predicate<String> registered)
            throws Exception {
        try (Connection connection = connect(datasource)) {
            List<String> candidates = new ArrayList<>();
            try (var rows =
                    connection
                            .getMetaData()
                            .getTables(
                                    connection.getCatalog(),
                                    null,
                                    "csv%",
                                    new String[] {"TABLE"})) {
                while (rows.next()) {
                    String name = rows.getString("TABLE_NAME");
                    if (CsvPhysicalNameUtils.isManagedTable(name)) candidates.add(name);
                }
            }
            try (var statement = connection.createStatement()) {
                statement.setQueryTimeout(30);
                for (String name : candidates) {
                    // Registration precedes CREATE, and table names are never reused.
                    // Check after discovery so a concurrent new import cannot be mistaken for an
                    // orphan.
                    if (!registered.test(name))
                        statement.execute(sql.buildDropOrphanTableSql(name));
                }
            }
        }
    }
}
