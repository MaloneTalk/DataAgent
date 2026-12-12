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
package io.github.malonetalk.agent.tools.impls;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.memory.Memory;
import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;
import io.github.malonetalk.agent.ToolCallContext;
import io.github.malonetalk.agent.datasource.QueryResult;
import io.github.malonetalk.agent.tools.DataAgentTool;
import io.github.malonetalk.agent.tools.ToolExceptionMapper;
import io.github.malonetalk.agent.tools.ToolResultBoConverter;
import io.github.malonetalk.config.ResultSnapshotProperties;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.model.bo.QuerySnapshotBo;
import io.github.malonetalk.model.bo.ToolResultBo;
import io.github.malonetalk.model.converter.ResultPreviewConverter;
import io.github.malonetalk.service.MetricClarificationService;
import io.github.malonetalk.service.PermissionService;
import io.github.malonetalk.service.QueryResultService;
import io.github.malonetalk.service.ResultSnapshotService;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.FileSystemUtils;

@RequiredArgsConstructor
@Slf4j
@Component
public class ExecutePythonTool implements DataAgentTool {

    private final MetricClarificationService clarification;

    private final PermissionService permissions;
    private final ToolExceptionMapper toolExceptionMapper;
    private final QueryResultService queryResults;
    private final ResultSnapshotService snapshots;
    private final ResultPreviewConverter preview;
    private final ResultSnapshotProperties properties;
    private final ObjectMapper objectMapper;

    private static final int TIMEOUT_SECONDS = 30;
    private static final int MAX_CONCURRENT = 5;
    private static final int MAX_OUTPUT_BYTES = 8192;
    private static final Set<String> OUTPUT_FORMATS = Set.of("csv", "xlsx", "json");
    private final Semaphore semaphore = new Semaphore(MAX_CONCURRENT);

    @Tool(
            name = "execute_python",
            converter = ToolResultBoConverter.class,
            description =
                    """
                    Execute Python code for data analysis. \
                    Available libraries: pandas, numpy, scipy. \
                    Provide a result_id from execute_sql or execute_python in this conversation. \
                    The server injects its complete rows as data (list of dicts) and column names as columns. \
                    Use those variables instead of copying or inventing input data. \
                    Assign computed rows to result, a JSON-compatible list of dicts with identical string keys \
                    and scalar values. For pandas use df.to_dict(orient='records'). \
                    The SQL preview is not the complete input: data includes all stored rows. \
                    Fractional input values are decimal.Decimal for exact decimal arithmetic; \
                    explicitly convert numeric columns to float for approximate statistics when needed. \
                    Use this for larger data processing, comparisons, statistics and analysis. \
                    Assign result to computed rows; the server saves them under a new Result ID and returns only a preview. \
                    Optionally set output_format to csv, xlsx or json to export result as a downloadable file. \
                    Do not write export files yourself. Prints are supplementary and limited.\
                    """)
    public ToolResultBo executePython(
            @ToolParam(
                            name = "result_id",
                            description = "Result ID returned by execute_sql or execute_python")
                    String resultId,
            @ToolParam(
                            name = "code",
                            description =
                                    """
                                    Python code to execute for data analysis. \
                                    Read injected data/columns and assign JSON-compatible rows to result.\
                                    """)
                    String code,
            @ToolParam(
                            name = "output_format",
                            description =
                                    "Optional export format for the computed result: csv, xlsx or"
                                            + " json",
                            required = false)
                    String outputFormat,
            Memory memory,
            ToolCallContext ctx) {
        return toolExceptionMapper.runResult(
                () -> {
                    clarification.requireResolved(ctx);
                    permissions.require(ctx.userId(), PermissionEnum.ANALYSIS_PYTHON_EXECUTE);
                    Optional<String> format =
                            Optional.ofNullable(outputFormat)
                                    .map(String::trim)
                                    .filter(value -> !value.isEmpty())
                                    .map(value -> value.toLowerCase(Locale.ROOT));
                    if (format.isPresent()) {
                        if (!OUTPUT_FORMATS.contains(format.get())) {
                            throw BusinessException.of(
                                    ErrorCode.BAD_REQUEST,
                                    "output_format must be csv, xlsx or json.");
                        }
                        permissions.require(ctx.userId(), PermissionEnum.ASSET_EXPORT_CREATE);
                    }
                    if (!semaphore.tryAcquire()) {
                        return failure("Error: too many concurrent Python executions.");
                    }
                    try {
                        QuerySnapshotBo source =
                                queryResults.resolve(resultId, memory.getMessages(), ctx);
                        return doExecute(code, source, format, ctx);
                    } finally {
                        semaphore.release();
                    }
                });
    }

    private ToolResultBo failure(String output) {
        return new ToolResultBo(output, Map.of("success", false));
    }

    private ToolResultBo doExecute(
            String code, QuerySnapshotBo source, Optional<String> format, ToolCallContext ctx) {
        Path tmpDir = null;
        Process process = null;
        try {
            tmpDir = Files.createTempDirectory("pyexec-");
            Path script = tmpDir.resolve("script.py");
            Files.writeString(tmpDir.resolve("analysis.py"), code);
            objectMapper.writeValue(tmpDir.resolve("input.json").toFile(), source.result());
            objectMapper.writeValue(
                    tmpDir.resolve("options.json").toFile(),
                    Map.of(
                            "max_rows", properties.getMaxRows(),
                            "max_bytes", properties.getMaxBytes(),
                            "output_format", format.orElse("")));
            Files.writeString(script, RUNNER);
            Path outputFile = tmpDir.resolve("output.log");

            process =
                    new ProcessBuilder(
                                    properties.getPythonCommand(),
                                    "-I",
                                    "-X",
                                    "utf8",
                                    script.toString())
                            .directory(tmpDir.toFile())
                            .redirectErrorStream(true)
                            .redirectOutput(outputFile.toFile())
                            .start();

            boolean finished = process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                process.waitFor(5, TimeUnit.SECONDS);
                return failure("Error: execution timed out after " + TIMEOUT_SECONDS + " seconds.");
            }

            String output;
            try (var input = Files.newInputStream(outputFile)) {
                output = new String(input.readNBytes(MAX_OUTPUT_BYTES), StandardCharsets.UTF_8);
            }
            if (Files.size(outputFile) > MAX_OUTPUT_BYTES) output += "\n[stdout truncated]";

            if (process.exitValue() != 0) {
                return failure("Error (exit " + process.exitValue() + "):\n" + output);
            }
            Path resultFile = tmpDir.resolve("result.json");
            if (Files.size(resultFile) > properties.getMaxBytes()) {
                return failure("Error: Python result exceeds the configured byte limit.");
            }
            List<Map<String, Object>> rows =
                    objectMapper
                            .readerFor(new TypeReference<List<Map<String, Object>>>() {})
                            .with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
                            .readValue(resultFile.toFile());
            if (rows.size() > properties.getMaxRows()) {
                return failure("Error: Python result exceeds the configured row limit.");
            }
            return saveResult(code, source, rows, format, tmpDir, output, ctx);
        } catch (IOException e) {
            log.error("Python execution I/O error", e);
            return failure("Error: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return failure("Error: execution interrupted.");
        } finally {
            if (process != null && process.isAlive()) process.destroyForcibly();
            if (tmpDir != null) {
                try {
                    FileSystemUtils.deleteRecursively(tmpDir);
                } catch (IOException ignored) {
                    // best-effort cleanup
                }
            }
        }
    }

    private ToolResultBo saveResult(
            String code,
            QuerySnapshotBo source,
            List<Map<String, Object>> rows,
            Optional<String> format,
            Path tmpDir,
            String output,
            ToolCallContext ctx) {
        List<String> columns = rows.isEmpty() ? List.of() : List.copyOf(rows.get(0).keySet());
        var derived =
                source.toBuilder()
                        .resultId(UUID.randomUUID().toString())
                        .result(new QueryResult(columns, rows, rows.size(), false))
                        .sourceResultId(source.resultId())
                        .code(code)
                        .build();
        Optional<Path> export = format.map(value -> tmpDir.resolve("result." + value));
        var reference = snapshots.save(derived, ctx, export);
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("success", true);
        metadata.put(QuerySnapshotBo.METADATA_KEY, reference);
        String text = "Result ID: " + derived.resultId() + "\n" + preview.format(derived.result());
        if (format.isPresent()) {
            String url = "/api/results/" + derived.resultId() + "/download";
            metadata.put("downloadUrl", url);
            metadata.put("outputFormat", format.get());
            text += "\nDownload URL: " + url;
        }
        return new ToolResultBo(text + "\n" + output, metadata);
    }

    private static final String RUNNER =
            """
            import json
            import os
            import runpy
            import tempfile
            from decimal import Decimal

            tempfile.tempdir = os.getcwd()

            with open('input.json', encoding='utf-8') as source:
                snapshot = json.load(source, parse_float=Decimal)
            with open('options.json', encoding='utf-8') as source:
                options = json.load(source)
            values = runpy.run_path('analysis.py', run_name='__main__', init_globals={
                'data': snapshot['rows'], 'columns': snapshot['columns']})
            result = values.get('result')
            if not isinstance(result, list) or any(not isinstance(row, dict) for row in result):
                raise ValueError('Assign result to a list of dict rows')
            if len(result) > options['max_rows']:
                raise ValueError('Result exceeds the configured row limit')
            columns = list(result[0]) if result else []
            keys = set(columns)
            for row in result:
                if set(row) != keys or any(not isinstance(key, str) for key in row):
                    raise ValueError('Result rows must have identical string keys')
                if any(value is not None and not isinstance(value, (str, int, float, bool, Decimal))
                       for value in row.values()):
                    raise ValueError('Result values must be JSON scalars')
                if any(isinstance(value, Decimal) and not value.is_finite() for value in row.values()):
                    raise ValueError('Result decimals must be finite')
            encoder = json.JSONEncoder(ensure_ascii=False, allow_nan=False)
            with open('result.json', 'w', encoding='utf-8') as target:
                size = 2
                target.write('[')
                for index, row in enumerate(result):
                    # The validated shape is flat; only Decimal needs exact numeric-token handling.
                    fields = (encoder.encode(key) + ':' +
                              (str(value) if isinstance(value, Decimal) else encoder.encode(value))
                              for key, value in row.items())
                    chunk = (',' if index else '') + '{' + ','.join(fields) + '}'
                    size += len(chunk.encode('utf-8'))
                    if size > options['max_bytes']:
                        raise ValueError('Result exceeds the configured byte limit')
                    target.write(chunk)
                target.write(']')

            output_format = options['output_format']
            if output_format == 'csv':
                import csv
                with open('result.csv', 'w', encoding='utf-8-sig', newline='') as target:
                    writer = csv.DictWriter(target, fieldnames=columns)
                    writer.writeheader()
                    writer.writerows(result)
            elif output_format == 'xlsx':
                from openpyxl import Workbook
                from openpyxl.cell import WriteOnlyCell
                workbook = Workbook(write_only=True)
                sheet = workbook.create_sheet('data')
                for row in [dict(zip(columns, columns)), *result]:
                    cells = []
                    for column in columns:
                        value = row[column]
                        if isinstance(value, int) and not isinstance(value, bool) and len(str(abs(value))) > 15:
                            value = str(value)
                        if isinstance(value, Decimal) and (len(value.as_tuple().digits) > 15 or
                                not Decimal(str(float(value))) == value):
                            value = str(value)
                        if isinstance(value, str) and len(value) > 32767:
                            raise ValueError('Excel cells support at most 32767 characters; use CSV or JSON')
                        cell = WriteOnlyCell(sheet, value=value)
                        if isinstance(value, str):
                            cell.data_type = 's'
                        cells.append(cell)
                    sheet.append(cells)
                workbook.save('result.xlsx')
            if output_format:
                if os.path.getsize('result.' + output_format) > options['max_bytes']:
                    raise ValueError('Export exceeds the configured byte limit')
            """;
}
