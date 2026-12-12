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
package io.github.malonetalk.infrastructure.python;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.malonetalk.config.properties.ResultSnapshotProperties;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.model.bo.PythonExecutionResultBo;
import io.github.malonetalk.model.bo.QueryResult;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
    private static final int MAX_OUTPUT_BYTES = 8192;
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

        /** 在当前作用域运行一次代码，保留失败类型和受限诊断输出；成功结果由调用方发布。 */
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
                    return failureWithOutput(
                            ErrorCode.REQUEST_TIMEOUT,
                            "Python execution timed out after " + TIMEOUT_SECONDS + " seconds.");
                String output = readOutput(workspace.resolve("output.log"));
                if (running.exitValue() != 0)
                    return PythonExecutionResultBo.failure(
                            ErrorCode.PYTHON_EXECUTION_FAILED,
                            "Python exited with code " + running.exitValue() + ":\n" + output);
                return readResult(workspace, format, output);
            } catch (IOException exception) {
                log.error("Python execution I/O error", exception);
                return failureWithOutput(
                        ErrorCode.PYTHON_EXECUTION_FAILED,
                        "Python execution failed: " + exception.getMessage());
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                return failureWithOutput(
                        ErrorCode.REQUEST_CANCELLED, "Python execution was cancelled.");
            }
        }

        /** 读取诊断失败不能覆盖原失败类型，尤其不能把取消或超时改写为普通 I/O 错误。 */
        private PythonExecutionResultBo failureWithOutput(ErrorCode errorCode, String message) {
            try {
                if (directory.isPresent()) {
                    Path outputFile = directory.orElseThrow().resolve("output.log");
                    if (Files.isRegularFile(outputFile)) {
                        String output = readOutput(outputFile);
                        if (!output.isBlank()) message += "\n" + output;
                    }
                }
            } catch (IOException exception) {
                log.debug("Failed to read Python diagnostic output", exception);
            }
            return PythonExecutionResultBo.failure(errorCode, message);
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

    private String readOutput(Path outputFile) throws IOException {
        String output;
        try (var input = Files.newInputStream(outputFile)) {
            output = new String(input.readNBytes(MAX_OUTPUT_BYTES), StandardCharsets.UTF_8);
        }
        return Files.size(outputFile) > MAX_OUTPUT_BYTES ? output + "\n[stdout truncated]" : output;
    }

    /** Python 与 Java 两侧都检查限制，避免把异常进程输出直接发布为可信结果。 */
    private PythonExecutionResultBo readResult(
            Path directory, Optional<String> format, String output) throws IOException {
        Path resultFile = directory.resolve("result.json");
        if (Files.size(resultFile) > properties.getMaxBytes())
            return PythonExecutionResultBo.failure(
                    ErrorCode.PAYLOAD_TOO_LARGE,
                    "Python result exceeds the configured byte limit.\n" + output);
        List<Map<String, Object>> rows =
                objectMapper
                        .readerFor(new TypeReference<List<Map<String, Object>>>() {})
                        .with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
                        .readValue(resultFile.toFile());
        if (rows.size() > properties.getMaxRows())
            return PythonExecutionResultBo.failure(
                    ErrorCode.PAYLOAD_TOO_LARGE,
                    "Python result exceeds the configured row limit.\n" + output);
        List<String> columns = rows.isEmpty() ? List.of() : List.copyOf(rows.get(0).keySet());
        return PythonExecutionResultBo.success(
                new QueryResult(columns, rows, rows.size(), false),
                output,
                format.map(value -> directory.resolve("result." + value)));
    }

    private void removeWorkspace(Path directory) {
        try {
            FileSystemUtils.deleteRecursively(directory);
        } catch (IOException ignored) {
            // 工作区仅包含本次执行生成的临时文件，清理失败不覆盖业务执行结果。
        }
    }
}
