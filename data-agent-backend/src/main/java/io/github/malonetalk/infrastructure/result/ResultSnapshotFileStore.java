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
package io.github.malonetalk.infrastructure.result;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.malonetalk.config.properties.ResultSnapshotProperties;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.QueryResult;
import io.github.malonetalk.model.bo.QuerySnapshotBo;
import io.github.malonetalk.model.bo.ResultSnapshotMetadataBo;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.FileSystemUtils;

/** 有行数和字节上限的快照文件存储；元信息与数据都存文件，访问权限由 Service 校验。 */
@Service
@Slf4j
@RequiredArgsConstructor
public class ResultSnapshotFileStore {
    private static final Set<String> FORMATS = Set.of("csv", "xlsx", "json");
    private final ResultSnapshotProperties properties;
    private final ObjectMapper objectMapper;

    /** 先写临时文件，再发布完整文件名；metadata.json 发布前不能对外读取快照。 */
    public long writeRows(Path directory, QueryResult result) throws IOException {
        Path part = directory.resolve("rows.part");
        long bytes = 0;
        try (var writer = Files.newBufferedWriter(part, StandardCharsets.UTF_8)) {
            for (var row : result.rows()) {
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
        Path directory = directory(metadata.resultId());
        byte[] content = objectMapper.writeValueAsBytes(metadata);
        if (content.length > properties.getMaxBytes())
            throw BusinessErrorBuilder.forType(ErrorType.RESULT_LIMIT_EXCEEDED).toException();
        Path temporary = directory.resolve("metadata.part");
        Files.write(temporary, content);
        Files.move(temporary, directory.resolve("metadata.json"), StandardCopyOption.ATOMIC_MOVE);
    }

    /** 只读取已发布的无行元信息；缺失或未发布时返回 empty。 */
    public Optional<ResultSnapshotMetadataBo> readMetadata(String resultId) throws IOException {
        if (!isResultId(resultId)) return Optional.empty();
        Path directory = directory(resultId);
        Path file = directory.resolve("metadata.json");
        if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)
                || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) return Optional.empty();
        try {
            if (Files.size(file) > properties.getMaxBytes())
                throw BusinessErrorBuilder.forType(ErrorType.RESULT_LIMIT_EXCEEDED).toException();
            var metadata =
                    objectMapper.readValue(
                            Files.readAllBytes(file), ResultSnapshotMetadataBo.class);
            requireValidMetadata(resultId, metadata);
            return Optional.of(metadata);
        } catch (NoSuchFileException exception) {
            // TTL 清理可能与读取同时发生；缺失快照交由业务层处理。
            return Optional.empty();
        }
    }

    private void requireValidMetadata(String resultId, ResultSnapshotMetadataBo metadata) {
        if (metadata == null
                || !resultId.equals(metadata.resultId())
                || metadata.userId() == null
                || metadata.userId() <= 0
                || metadata.sessionId() == null
                || metadata.sessionId().isBlank()
                || metadata.expiresAt() == null
                || metadata.snapshot() == null
                || !resultId.equals(metadata.snapshot().resultId())
                || metadata.snapshot().source() == null
                || metadata.snapshot().result() == null
                || metadata.snapshot().result().columns() == null
                || metadata.snapshot().result().rows() == null
                || !metadata.snapshot().result().rows().isEmpty())
            throw BusinessErrorBuilder.forType(ErrorType.RESULT_UNAVAILABLE).toException();
    }

    /** 枚举固定根目录内的快照目录；忽略非 UUID 目录和符号链接。 */
    public List<Path> directories() throws IOException {
        Path root = properties.getDirectory().toAbsolutePath().normalize();
        if (!Files.isDirectory(root)) return List.of();
        try (var entries = Files.list(root)) {
            return entries.filter(path -> isResultId(path.getFileName().toString()))
                    .filter(path -> Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS))
                    .toList();
        }
    }

    public String copyExport(Path file, Path directory) throws IOException {
        String name = file.getFileName().toString();
        String format = name.startsWith("result.") ? name.substring(7) : "";
        if (!FORMATS.contains(format) || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("Invalid result export file.")
                    .toException();
        }
        if (Files.size(file) > properties.getMaxBytes())
            throw BusinessErrorBuilder.forType(ErrorType.RESULT_LIMIT_EXCEEDED).toException();
        Files.copy(file, directory.resolve(name));
        return format;
    }

    public QuerySnapshotBo loadRows(QuerySnapshotBo snapshot) {
        Path file = directory(snapshot.resultId()).resolve("rows.jsonl");
        try {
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

    public Path directory(String resultId) {
        if (!isResultId(resultId))
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("Invalid result_id.")
                    .toException();
        return properties.getDirectory().toAbsolutePath().normalize().resolve(resultId);
    }

    public boolean isResultId(String resultId) {
        if (resultId == null) return false;
        try {
            return UUID.fromString(resultId).toString().equals(resultId);
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    public boolean removeFiles(Path directory) {
        Path target = directory.toAbsolutePath().normalize();
        Path root = properties.getDirectory().toAbsolutePath().normalize();
        if (!root.equals(target.getParent()) || !isResultId(target.getFileName().toString()))
            throw new IllegalArgumentException(
                    "Snapshot directory must be within the configured root");
        try {
            FileSystemUtils.deleteRecursively(target);
            return true;
        } catch (IOException exception) {
            log.warn("Failed to clean analysis result {}", directory.getFileName(), exception);
            return false;
        }
    }
}
