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
package io.github.malonetalk.infrastructure.python;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.PythonExecutionResultBo;
import io.github.malonetalk.model.bo.QueryResult;
import io.github.malonetalk.properties.ResultSnapshotProperties;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.util.FileSystemUtils;

/** 管理 Python 并发额度、子进程和临时工作区，不负责业务鉴权或结果发布。 */
@Component
@RequiredArgsConstructor
@Slf4j
public class PythonProcessRunner {
    private static final int TIMEOUT_SECONDS = 30;
    private static final int MAX_DIAGNOSTIC_BYTES = 4096;
    private static final Set<String> DIAGNOSTIC_TYPES =
            Set.of(
                    "SyntaxError",
                    "IndentationError",
                    "TabError",
                    "NameError",
                    "AttributeError",
                    "TypeError",
                    "ValueError",
                    "KeyError",
                    "IndexError",
                    "ZeroDivisionError",
                    "ArithmeticError",
                    "OverflowError",
                    "MemoryError",
                    "RecursionError",
                    "ImportError",
                    "ModuleNotFoundError",
                    "OSError",
                    "FileNotFoundError",
                    "PermissionError",
                    "RuntimeError",
                    "AssertionError",
                    "UnicodeError",
                    "UnicodeDecodeError",
                    "UnicodeEncodeError",
                    "NotImplementedError");
    private final Semaphore semaphore = new Semaphore(5);
    private final ResultSnapshotProperties properties;
    private final ObjectMapper objectMapper;

    /** 在读取完整源结果前取得额度；调用方用 try-with-resources 覆盖执行及结果发布。 */
    public Optional<Execution> tryStart() {
        return semaphore.tryAcquire() ? Optional.of(new Execution()) : Optional.empty();
    }

    /** 临时导出必须在 close 前复制到结果存储，失败和正常退出均释放同一额度。 */
    public final class Execution implements AutoCloseable {
        private Optional<Path> directory = Optional.empty();
        private Optional<Process> process = Optional.empty();
        private boolean closed;

        /** 运行一次代码；仅返回安全诊断，stdout/stderr 留在临时目录，不进入会话消息。 */
        public PythonExecutionResultBo run(
                String code, QueryResult source, Optional<String> format) {
            if (closed || directory.isPresent())
                throw new IllegalStateException("Python execution can only run once");
            try {
                Path workspace = Files.createTempDirectory("pyexec-");
                directory = Optional.of(workspace);
                prepareWorkspace(workspace, code, source, format);
                Process running = startProcess(workspace);
                process = Optional.of(running);
                if (!awaitCompletion(running))
                    return PythonExecutionResultBo.failure(
                            ErrorCode.REQUEST_TIMEOUT,
                            "Python execution timed out after " + TIMEOUT_SECONDS + " seconds.");
                if (running.exitValue() != 0)
                    return PythonExecutionResultBo.failure(
                            ErrorCode.PYTHON_EXECUTION_FAILED,
                            readDiagnostic(workspace.resolve("diagnostic.json")));
                return readResult(workspace, format);
            } catch (IOException exception) {
                throw BusinessErrorBuilder.forType(ErrorType.PYTHON_ANALYSIS_FAILED)
                        .message("Python execution failed while preparing or reading result files.")
                        .cause(exception)
                        .toException();
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                return PythonExecutionResultBo.failure(
                        ErrorCode.REQUEST_CANCELLED, "Python execution was cancelled.");
            }
        }

        @Override
        public void close() {
            if (closed) return;
            closed = true;
            try {
                process.filter(Process::isAlive).ifPresent(Process::destroyForcibly);
                directory.ifPresent(PythonProcessRunner.this::removeWorkspace);
            } finally {
                semaphore.release();
            }
        }
    }

    private void prepareWorkspace(
            Path directory, String code, QueryResult source, Optional<String> format)
            throws IOException {
        Files.writeString(directory.resolve("analysis.py"), code);
        objectMapper.writeValue(directory.resolve("input.json").toFile(), source);
        objectMapper.writeValue(
                directory.resolve("options.json").toFile(),
                Map.of(
                        "max_rows", properties.getMaxRows(),
                        "max_bytes", properties.getMaxBytes(),
                        "output_format", format.orElse("")));
        try (var runner = new ClassPathResource("python/analysis_runner.py").getInputStream()) {
            Files.copy(runner, directory.resolve("script.py"));
        }
    }

    private Process startProcess(Path directory) throws IOException {
        return new ProcessBuilder(
                        properties.getPythonCommand(),
                        "-I",
                        "-X",
                        "utf8",
                        directory.resolve("script.py").toString())
                .directory(directory.toFile())
                .redirectErrorStream(true)
                .redirectOutput(directory.resolve("output.log").toFile())
                .start();
    }

    private boolean awaitCompletion(Process process) throws InterruptedException {
        if (process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) return true;
        process.destroyForcibly();
        process.waitFor(5, TimeUnit.SECONDS);
        return false;
    }

    /** 即使脚本自行写入诊断文件，也只接受固定类型、校验代码和数值位置，不回显任意文本。 */
    private String readDiagnostic(Path file) {
        String fallback =
                "Python analysis failed. Check the script and assign valid rows to result.";
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) return fallback;
        try (var input = Files.newInputStream(file)) {
            byte[] bytes = input.readNBytes(MAX_DIAGNOSTIC_BYTES + 1);
            if (bytes.length > MAX_DIAGNOSTIC_BYTES) return fallback;
            JsonNode diagnostic = objectMapper.readTree(bytes);
            if (diagnostic == null || !diagnostic.isObject()) return fallback;
            String type = diagnostic.path("type").asText("");
            StringBuilder text =
                    new StringBuilder("Python analysis failed (")
                            .append(DIAGNOSTIC_TYPES.contains(type) ? type : "Exception")
                            .append(')');
            diagnosticPosition(diagnostic.path("line"))
                    .ifPresent(
                            line -> {
                                text.append(" at analysis.py line ").append(line);
                                diagnosticPosition(diagnostic.path("column"))
                                        .ifPresent(
                                                column -> text.append(", column ").append(column));
                            });
            return text.append(". ")
                    .append(validationMessage(diagnostic.path("code").asText("")))
                    .toString();
        } catch (IOException exception) {
            log.warn("Python diagnostic unavailable: operation=python.diagnostic outcome=degraded");
            return fallback;
        }
    }

    private Optional<Integer> diagnosticPosition(JsonNode position) {
        return position.isIntegralNumber()
                        && position.canConvertToInt()
                        && position.intValue() > 0
                        && position.intValue() <= 1_000_000
                ? Optional.of(position.intValue())
                : Optional.empty();
    }

    private String validationMessage(String code) {
        return switch (code) {
            case "result_shape" -> "Assign result to a list of dict rows.";
            case "row_limit" -> "Result exceeds the configured row limit.";
            case "columns" -> "Result rows must have identical string keys.";
            case "scalar" -> "Result values must be JSON scalars.";
            case "finite" -> "Result numbers must be finite.";
            case "result_bytes" -> "Result exceeds the configured byte limit.";
            case "excel_cell" -> "Excel cells support at most 32767 characters; use CSV or JSON.";
            case "export_bytes" -> "Export exceeds the configured byte limit.";
            default -> "Check the script and assign valid rows to result.";
        };
    }

    /** Python 与 Java 两侧都检查限制，避免把异常进程输出直接发布为可信结果。 */
    private PythonExecutionResultBo readResult(Path directory, Optional<String> format)
            throws IOException {
        Path resultFile = directory.resolve("result.json");
        if (Files.size(resultFile) > properties.getMaxBytes())
            return PythonExecutionResultBo.failure(
                    ErrorCode.PAYLOAD_TOO_LARGE,
                    "Python result exceeds the configured byte limit.");
        List<Map<String, Object>> rows =
                objectMapper
                        .readerFor(new TypeReference<List<Map<String, Object>>>() {})
                        .with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
                        .readValue(resultFile.toFile());
        if (rows.size() > properties.getMaxRows())
            return PythonExecutionResultBo.failure(
                    ErrorCode.PAYLOAD_TOO_LARGE, "Python result exceeds the configured row limit.");
        List<String> columns = rows.isEmpty() ? List.of() : List.copyOf(rows.get(0).keySet());
        return PythonExecutionResultBo.success(
                new QueryResult(columns, rows, rows.size(), false),
                "",
                format.map(value -> directory.resolve("result." + value)));
    }

    private void removeWorkspace(Path directory) {
        try {
            FileSystemUtils.deleteRecursively(directory);
        } catch (IOException exception) {
            // 清理失败在此终结，保留故障堆栈但不覆盖业务执行结果。
            log.error(
                    "Failed to remove Python workspace: operation=python.cleanup outcome=failed",
                    exception);
        }
    }
}
