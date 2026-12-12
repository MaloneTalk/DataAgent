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
import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.memory.Memory;
import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;
import io.github.malonetalk.agent.ToolCallContext;
import io.github.malonetalk.agent.datasource.QueryResult;
import io.github.malonetalk.agent.tools.DataAgentTool;
import io.github.malonetalk.agent.tools.ToolExceptionMapper;
import io.github.malonetalk.agent.tools.ToolResultBoConverter;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.model.bo.QuerySnapshotBo;
import io.github.malonetalk.model.bo.ToolResultBo;
import io.github.malonetalk.model.converter.ChartConverter;
import io.github.malonetalk.service.MetricClarificationService;
import io.github.malonetalk.service.PermissionService;
import io.github.malonetalk.service.QueryResultService;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
    private final ChartConverter converter;
    private final ObjectMapper objectMapper;

    private static final int TIMEOUT_SECONDS = 30;
    private static final int MAX_CONCURRENT = 5;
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
                    Prints are supplementary; only result is saved for charts and reports under a new Result ID. \
                    Only use this when statistical computation \
                    (correlation, regression, distribution tests, etc.) cannot be done in SQL.\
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
            Memory memory,
            ToolCallContext ctx) {
        return toolExceptionMapper.runResult(
                () -> {
                    clarification.requireResolved(ctx);
                    permissions.require(ctx.userId(), PermissionEnum.ANALYSIS_PYTHON_EXECUTE);
                    QuerySnapshotBo source =
                            queryResults.resolve(resultId, memory.getMessages(), ctx);

                    if (!semaphore.tryAcquire()) {
                        return failure("Error: too many concurrent Python executions.");
                    }
                    try {
                        PythonRun run = doExecute(code, source.result());
                        if (run.result().isEmpty()) {
                            return failure(run.output());
                        }
                        var derived =
                                source.toBuilder()
                                        .resultId(UUID.randomUUID().toString())
                                        .result(run.result().get())
                                        .sourceResultId(resultId)
                                        .code(code)
                                        .build();
                        var snapshot = converter.snapshot(derived);
                        if (snapshot.isEmpty()) {
                            return failure(
                                    "Error: Python result exceeds snapshot size limit. Return fewer"
                                            + " rows or aggregate the result.");
                        }
                        return new ToolResultBo(
                                "Result ID: "
                                        + derived.resultId()
                                        + "\n"
                                        + derived.result()
                                        + "\n"
                                        + run.output(),
                                Map.of(
                                        "success",
                                        true,
                                        QuerySnapshotBo.METADATA_KEY,
                                        snapshot.get()));
                    } finally {
                        semaphore.release();
                    }
                });
    }

    private ToolResultBo failure(String output) {
        return new ToolResultBo(output, Map.of("success", false));
    }

    private PythonRun doExecute(String code, QueryResult input) {
        Path tmpDir = null;
        try {
            tmpDir = Files.createTempDirectory("pyexec-");
            Path script = tmpDir.resolve("script.py");
            Files.writeString(tmpDir.resolve("analysis.py"), code);
            objectMapper.writeValue(tmpDir.resolve("input.json").toFile(), input);
            Files.writeString(script, RUNNER);
            Path outputFile = tmpDir.resolve("output.log");

            var process =
                    new ProcessBuilder("python3", "-I", "-X", "utf8", script.toString())
                            .directory(tmpDir.toFile())
                            .redirectErrorStream(true)
                            .redirectOutput(outputFile.toFile())
                            .start();

            boolean finished = process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                process.waitFor(5, TimeUnit.SECONDS);
                return new PythonRun(
                        "Error: execution timed out after " + TIMEOUT_SECONDS + " seconds.",
                        Optional.empty());
            }

            String output = Files.readString(outputFile, StandardCharsets.UTF_8);

            if (process.exitValue() != 0) {
                return new PythonRun(
                        "Error (exit " + process.exitValue() + "):\n" + output, Optional.empty());
            }
            List<Map<String, Object>> rows =
                    objectMapper.readValue(
                            tmpDir.resolve("result.json").toFile(), new TypeReference<>() {});
            List<String> columns = rows.isEmpty() ? List.of() : List.copyOf(rows.get(0).keySet());
            return new PythonRun(
                    output, Optional.of(new QueryResult(columns, rows, rows.size(), false)));
        } catch (IOException e) {
            log.error("Python execution I/O error", e);
            return new PythonRun("Error: " + e.getMessage(), Optional.empty());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new PythonRun("Error: execution interrupted.", Optional.empty());
        } finally {
            if (tmpDir != null) {
                try {
                    FileSystemUtils.deleteRecursively(tmpDir);
                } catch (IOException ignored) {
                    // best-effort cleanup
                }
            }
        }
    }

    private static final String RUNNER =
            """
            import json
            import runpy

            with open('input.json', encoding='utf-8') as source:
                snapshot = json.load(source)
            values = runpy.run_path('analysis.py', run_name='__main__', init_globals={
                'data': snapshot['rows'], 'columns': snapshot['columns']})
            result = values.get('result')
            if not isinstance(result, list) or any(not isinstance(row, dict) for row in result):
                raise ValueError('Assign result to a list of dict rows')
            keys = set(result[0]) if result else set()
            for row in result:
                if set(row) != keys or any(not isinstance(key, str) for key in row):
                    raise ValueError('Result rows must have identical string keys')
                if any(value is not None and not isinstance(value, (str, int, float, bool))
                       for value in row.values()):
                    raise ValueError('Result values must be JSON scalars')
            with open('result.json', 'w', encoding='utf-8') as target:
                json.dump(result, target, ensure_ascii=False, allow_nan=False)
            """;

    private record PythonRun(String output, Optional<QueryResult> result) {}
}
