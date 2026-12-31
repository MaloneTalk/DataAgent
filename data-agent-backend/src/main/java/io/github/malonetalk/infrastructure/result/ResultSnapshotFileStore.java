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
package io.github.malonetalk.infrastructure.result;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.QueryResult;
import io.github.malonetalk.model.bo.QuerySnapshotBo;
import io.github.malonetalk.model.bo.ResultSnapshotMetadataBo;
import io.github.malonetalk.properties.ResultSnapshotProperties;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.FileSystemUtils;

/** 按会话隔离有界快照文件；旧平铺目录仅在元信息会话完全一致时兼容读取。 */
@Component
@Slf4j
@RequiredArgsConstructor
public class ResultSnapshotFileStore {
    private final ResultSnapshotProperties properties;
    private final SessionResultPaths paths;
    private final ObjectMapper objectMapper;

    /** 先写临时文件，再发布完整文件名；metadata.json 发布前不能对外读取快照。 */
    public long writeRows(Path directory, QueryResult result, Runnable checkActive)
            throws IOException {
        Path part = directory.resolve("rows.part");
        long bytes = 0;
        try (var writer = Files.newBufferedWriter(part, StandardCharsets.UTF_8)) {
            for (var row : result.rows()) {
                checkActive.run();
                String line = objectMapper.writeValueAsString(row);
                bytes += line.getBytes(StandardCharsets.UTF_8).length + 1L;
                if (bytes > properties.getMaxBytes())
                    throw BusinessErrorBuilder.forType(ErrorType.RESULT_LIMIT_EXCEEDED)
                            .toException();
                writer.write(line);
                writer.write('\n');
            }
        }
        Files.move(part, directory.resolve("rows.jsonl"));
        return bytes;
    }

    /** 最后原子发布元信息，作为数据行及初始附件均已写完的标记。 */
    public void writeMetadata(ResultSnapshotMetadataBo metadata) throws IOException {
        Path directory = directory(metadata.sessionId(), metadata.resultId());
        byte[] content = objectMapper.writeValueAsBytes(metadata);
        if (content.length > properties.getMaxBytes())
            throw BusinessErrorBuilder.forType(ErrorType.RESULT_LIMIT_EXCEEDED).toException();
        Path temporary = directory.resolve("metadata.part");
        Files.write(temporary, content);
        Files.move(temporary, directory.resolve("metadata.json"), StandardCopyOption.ATOMIC_MOVE);
    }

    /** 只读取指定会话的新目录或归属相符的旧平铺目录，不搜索其他会话目录。 */
    public Optional<ResultSnapshotMetadataBo> readMetadata(String sessionId, String resultId)
            throws IOException {
        return findStored(sessionId, resultId).map(StoredSnapshot::metadata);
    }

    /** 定位已发布的本会话快照目录，供数据行和附件复用相同的旧版兼容规则。 */
    public Path publishedDirectory(String sessionId, String resultId) throws IOException {
        return findStored(sessionId, resultId)
                .map(StoredSnapshot::directory)
                .orElseThrow(
                        () ->
                                BusinessErrorBuilder.forType(ErrorType.RESULT_UNAVAILABLE)
                                        .toException());
    }

    private Optional<StoredSnapshot> findStored(String sessionId, String resultId)
            throws IOException {
        paths.sessionDirectory(sessionId);
        if (!paths.isResultId(resultId)) return Optional.empty();
        Path scoped = directory(sessionId, resultId);
        Optional<ResultSnapshotMetadataBo> metadata = readMetadata(scoped);
        if (metadata.isPresent())
            return metadata.filter(value -> sessionId.equals(value.sessionId()))
                    .map(value -> new StoredSnapshot(scoped, value));
        Path legacy = paths.root().resolve(resultId);
        return readMetadata(legacy)
                .filter(value -> sessionId.equals(value.sessionId()))
                .map(value -> new StoredSnapshot(legacy, value));
    }

    private Optional<ResultSnapshotMetadataBo> readMetadata(Path directory) throws IOException {
        Path file = directory.resolve("metadata.json");
        if (!isDirectory(directory) || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS))
            return Optional.empty();
        try {
            if (Files.size(file) > properties.getMaxBytes())
                throw BusinessErrorBuilder.forType(ErrorType.RESULT_LIMIT_EXCEEDED).toException();
            var metadata =
                    objectMapper.readValue(
                            Files.readAllBytes(file), ResultSnapshotMetadataBo.class);
            requireValidMetadata(directory, metadata);
            return Optional.of(metadata);
        } catch (NoSuchFileException exception) {
            return Optional.empty();
        }
    }

    private void requireValidMetadata(Path directory, ResultSnapshotMetadataBo metadata) {
        String resultId = directory.getFileName().toString();
        if (metadata == null
                || !resultId.equals(metadata.resultId())
                || metadata.userId() == null
                || metadata.userId() <= 0
                || metadata.sessionId() == null
                || metadata.sessionId().isBlank()
                || metadata.snapshot() == null
                || !resultId.equals(metadata.snapshot().resultId())
                || metadata.snapshot().source() == null
                || metadata.snapshot().result() == null
                || metadata.snapshot().result().columns() == null
                || metadata.snapshot().result().rows() == null
                || !metadata.snapshot().result().rows().isEmpty())
            throw BusinessErrorBuilder.forType(ErrorType.RESULT_UNAVAILABLE).toException();
        if (!directory.equals(paths.root().resolve(resultId))
                && !directory.equals(paths.resultDirectory(metadata.sessionId(), resultId)))
            throw BusinessErrorBuilder.forType(ErrorType.RESULT_UNAVAILABLE).toException();
    }

    /** 枚举元信息，限定会话时只枚举其目录及旧平铺目录；不读取数据行。 */
    public List<ResultSnapshotMetadataBo> listMetadata(Optional<String> sessionId)
            throws IOException {
        List<Path> directories = new ArrayList<>();
        if (sessionId.isPresent()) {
            directories.addAll(
                    resultDirectories(paths.sessionDirectory(sessionId.get()).resolve("results")));
        } else {
            for (Path session : childDirectories(paths.root().resolve("sessions"))) {
                if (session.getFileName().toString().matches("[0-9a-f]{64}"))
                    directories.addAll(resultDirectories(session.resolve("results")));
            }
        }
        directories.addAll(resultDirectories(paths.root()));
        Map<String, ResultSnapshotMetadataBo> available = new LinkedHashMap<>();
        for (Path directory : directories) {
            try {
                readMetadata(directory)
                        .filter(value -> sessionId.map(value.sessionId()::equals).orElse(true))
                        .ifPresent(
                                value ->
                                        available.putIfAbsent(
                                                value.sessionId() + "/" + value.resultId(), value));
            } catch (BusinessException exception) {
                log.warn(
                        "Analysis result skipped: resultId={}, errorCode={}",
                        directory.getFileName(),
                        exception.getErrorCode());
            } catch (IOException exception) {
                log.error("Failed to list analysis result {}", directory.getFileName(), exception);
            }
        }
        return List.copyOf(available.values());
    }

    private List<Path> resultDirectories(Path parent) throws IOException {
        return childDirectories(parent).stream()
                .filter(path -> paths.isResultId(path.getFileName().toString()))
                .toList();
    }

    private List<Path> childDirectories(Path parent) throws IOException {
        if (!isDirectory(parent)) return List.of();
        try (var entries = Files.list(parent)) {
            return entries.filter(this::isDirectory).toList();
        }
    }

    private boolean isDirectory(Path directory) {
        Path root = paths.root();
        if (!directory.startsWith(root)) return false;
        for (Path current = directory;
                current != null && current.startsWith(root);
                current = current.getParent()) {
            if (!Files.isDirectory(current, LinkOption.NOFOLLOW_LINKS)) return false;
        }
        return true;
    }

    /** 从已确认归属的会话目录读取完整行，并在逐行读取时响应取消。 */
    public QuerySnapshotBo loadRows(
            String sessionId, QuerySnapshotBo snapshot, Runnable checkActive) {
        try {
            Path file = publishedDirectory(sessionId, snapshot.resultId()).resolve("rows.jsonl");
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS))
                throw BusinessErrorBuilder.forType(ErrorType.RESULT_UNAVAILABLE).toException();
            if (Files.size(file) > properties.getMaxBytes())
                throw BusinessErrorBuilder.forType(ErrorType.RESULT_LIMIT_EXCEEDED).toException();
            var reader =
                    objectMapper
                            .readerFor(new TypeReference<Map<String, Object>>() {})
                            .with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
            List<Map<String, Object>> rows = new ArrayList<>();
            try (var lines = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                String line;
                while ((line = lines.readLine()) != null) {
                    checkActive.run();
                    if (rows.size() >= properties.getMaxRows())
                        throw BusinessErrorBuilder.forType(ErrorType.RESULT_LIMIT_EXCEEDED)
                                .toException();
                    rows.add(reader.readValue(line));
                }
            }
            if (rows.size() != snapshot.result().totalRows())
                throw BusinessErrorBuilder.forType(ErrorType.RESULT_UNAVAILABLE).toException();
            return snapshot.toBuilder()
                    .result(
                            new QueryResult(
                                    snapshot.result().columns(),
                                    rows,
                                    snapshot.result().totalRows(),
                                    snapshot.result().truncated()))
                    .build();
        } catch (NoSuchFileException exception) {
            throw BusinessErrorBuilder.forType(ErrorType.RESULT_UNAVAILABLE).toException();
        } catch (IOException exception) {
            throw BusinessErrorBuilder.forType(ErrorType.OPERATION_FAILED)
                    .message("Failed to read analysis result.")
                    .cause(exception)
                    .toException();
        }
    }

    public void createDirectory(Path directory) throws IOException {
        Files.createDirectories(directory.getParent());
        Files.createDirectory(directory);
    }

    public Path directory(String sessionId, String resultId) {
        return paths.resultDirectory(sessionId, resultId);
    }

    /** 只清理本次发布失败的新会话快照目录，不承担后台数据回收。 */
    public boolean removeFiles(Path directory) {
        Path target = directory.toAbsolutePath().normalize();
        Path sessions = paths.root().resolve("sessions");
        if (!target.startsWith(sessions))
            throw new IllegalArgumentException(
                    "Snapshot directory must be within the configured root");
        Path relative = sessions.relativize(target);
        if (relative.getNameCount() != 3
                || !relative.getName(0).toString().matches("[0-9a-f]{64}")
                || !relative.getName(1).toString().equals("results")
                || !paths.isResultId(relative.getName(2).toString()))
            throw new IllegalArgumentException(
                    "Snapshot directory must be within a configured session directory");
        try {
            if (isDirectory(target)) FileSystemUtils.deleteRecursively(target);
            return true;
        } catch (IOException exception) {
            log.error("Failed to clean analysis result {}", directory.getFileName(), exception);
            return false;
        }
    }

    private record StoredSnapshot(Path directory, ResultSnapshotMetadataBo metadata) {}
}
