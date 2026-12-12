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
package io.github.malonetalk.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.malonetalk.agent.ToolCallContext;
import io.github.malonetalk.agent.datasource.QueryResult;
import io.github.malonetalk.config.ResultSnapshotProperties;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.mapper.ResultSnapshotMapper;
import io.github.malonetalk.model.bo.QuerySnapshotBo;
import io.github.malonetalk.model.po.ResultSnapshotPo;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.util.FileSystemUtils;

/** Owns bounded local result files and their small, expiring database records. */
@Service
@Slf4j
@RequiredArgsConstructor
public class ResultSnapshotService {
    private static final Set<String> FORMATS = Set.of("csv", "xlsx", "json");
    private final ResultSnapshotMapper mapper;
    private final ResultSnapshotProperties properties;
    private final ObjectMapper objectMapper;

    public Map<String, Object> save(QuerySnapshotBo snapshot, ToolCallContext context) {
        return save(snapshot, context, Optional.empty());
    }

    public Map<String, Object> save(
            QuerySnapshotBo snapshot, ToolCallContext context, Optional<Path> exportFile) {
        var result = snapshot.result();
        if (result.rows().size() > properties.getMaxRows()
                || result.totalRows() != result.rows().size()) throw limitExceeded();
        Path directory = directory(snapshot.resultId());
        boolean created = false;
        boolean published = false;
        try {
            Files.createDirectories(directory.getParent());
            Files.createDirectory(directory);
            created = true;
            Path part = directory.resolve("rows.part");
            long bytes = 0;
            try (var writer = Files.newBufferedWriter(part, StandardCharsets.UTF_8)) {
                for (var row : result.rows()) {
                    String line = objectMapper.writeValueAsString(row);
                    bytes += line.getBytes(StandardCharsets.UTF_8).length + 1L;
                    if (bytes > properties.getMaxBytes()) throw limitExceeded();
                    writer.write(line);
                    writer.write('\n');
                }
            }
            Files.move(part, directory.resolve("rows.jsonl"));
            var descriptor =
                    snapshot.toBuilder()
                            .result(
                                    new QueryResult(
                                            result.columns(),
                                            List.of(),
                                            result.totalRows(),
                                            result.truncated()))
                            .build();
            String metadata = objectMapper.writeValueAsString(descriptor);
            if (metadata.getBytes(StandardCharsets.UTF_8).length > properties.getMaxBytes())
                throw limitExceeded();
            ResultSnapshotPo record = new ResultSnapshotPo();
            record.setId(snapshot.resultId());
            record.setUserId(context.userId());
            record.setSessionId(context.sessionId());
            record.setMetadataJson(metadata);
            record.setByteSize(bytes);
            record.setExpiresAt(LocalDateTime.now().plusHours(properties.getTtlHours()));
            Optional.ofNullable(snapshot.expiresAt())
                    .map(LocalDateTime::parse)
                    .filter(parentExpiry -> parentExpiry.isBefore(record.getExpiresAt()))
                    .ifPresent(record::setExpiresAt);
            record.setCreatorId((long) context.userId());
            record.setUpdaterId((long) context.userId());
            if (exportFile.isPresent()) copyExport(exportFile.get(), directory, record);
            requireLive(record);
            if (mapper.insert(record) != 1) {
                throw BusinessException.of(
                        ErrorCode.OPERATION_FAILED, "Failed to save analysis result.");
            }
            published = true;
            return Map.of(
                    "resultId",
                    snapshot.resultId(),
                    "storedExternally",
                    true,
                    "returnedRows",
                    result.totalRows(),
                    "truncated",
                    result.truncated());
        } catch (IOException exception) {
            throw BusinessException.of(
                    ErrorCode.OPERATION_FAILED, "Failed to store analysis result.", exception);
        } finally {
            if (created && !published) removeFiles(directory);
        }
    }

    private void copyExport(Path file, Path directory, ResultSnapshotPo record) throws IOException {
        String name = file.getFileName().toString();
        String format = name.startsWith("result.") ? name.substring(7) : "";
        if (!FORMATS.contains(format) || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            throw BusinessException.of(ErrorCode.BAD_REQUEST, "Invalid result export file.");
        }
        if (Files.size(file) > properties.getMaxBytes()) throw limitExceeded();
        Files.copy(file, directory.resolve(name));
        record.setOutputFormat(format);
    }

    public Optional<QuerySnapshotBo> findMetadata(String resultId, ToolCallContext context) {
        if (!isResultId(resultId)) return Optional.empty();
        return Optional.ofNullable(mapper.selectById(resultId))
                .map(
                        record -> {
                            if (!record.getUserId().equals(context.userId())
                                    || !record.getSessionId().equals(context.sessionId())) {
                                throw BusinessException.of(ErrorCode.RESOURCE_NOT_FOUND);
                            }
                            return describe(record);
                        });
    }

    public QuerySnapshotBo describe(ResultSnapshotPo record) {
        requireLive(record);
        try {
            return objectMapper
                    .readValue(record.getMetadataJson(), QuerySnapshotBo.class)
                    .toBuilder()
                    .expiresAt(record.getExpiresAt().toString())
                    .build();
        } catch (IOException exception) {
            throw BusinessException.of(
                    ErrorCode.OPERATION_FAILED, "Failed to read result metadata.", exception);
        }
    }

    public QuerySnapshotBo loadRows(QuerySnapshotBo snapshot) {
        Path file = directory(snapshot.resultId()).resolve("rows.jsonl");
        try {
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) throw unavailable();
            if (Files.size(file) > properties.getMaxBytes()) throw limitExceeded();
            var reader =
                    objectMapper
                            .readerFor(new TypeReference<Map<String, Object>>() {})
                            .with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
            List<Map<String, Object>> rows = new ArrayList<>();
            try (var lines = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                String line;
                while ((line = lines.readLine()) != null) {
                    if (rows.size() >= properties.getMaxRows()) throw limitExceeded();
                    rows.add(reader.readValue(line));
                }
            }
            if (rows.size() != snapshot.result().totalRows()) throw unavailable();
            return snapshot.toBuilder()
                    .result(
                            new QueryResult(
                                    snapshot.result().columns(),
                                    rows,
                                    snapshot.result().totalRows(),
                                    snapshot.result().truncated()))
                    .build();
        } catch (NoSuchFileException exception) {
            throw unavailable();
        } catch (IOException exception) {
            throw BusinessException.of(
                    ErrorCode.OPERATION_FAILED, "Failed to read analysis result.", exception);
        }
    }

    public ResultSnapshotPo requireOwned(String resultId, int userId) {
        if (!isResultId(resultId)) throw BusinessException.of(ErrorCode.RESOURCE_NOT_FOUND);
        var record =
                Optional.ofNullable(mapper.selectById(resultId))
                        .filter(value -> value.getUserId() == userId)
                        .orElseThrow(() -> BusinessException.of(ErrorCode.RESOURCE_NOT_FOUND));
        requireLive(record);
        return record;
    }

    public Path exportPath(ResultSnapshotPo record) {
        String format =
                Optional.ofNullable(record.getOutputFormat())
                        .filter(FORMATS::contains)
                        .orElseThrow(
                                () ->
                                        BusinessException.of(
                                                ErrorCode.RESOURCE_NOT_FOUND,
                                                "This result has no exported file."));
        Path file = directory(record.getId()).resolve("result." + format);
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) throw unavailable();
        return file;
    }

    @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
    public void cleanExpired() {
        for (var record :
                mapper.selectList(
                        Wrappers.<ResultSnapshotPo>lambdaQuery()
                                .select(ResultSnapshotPo::getId)
                                .le(ResultSnapshotPo::getExpiresAt, LocalDateTime.now())
                                .last("LIMIT 100"))) {
            if (removeFiles(directory(record.getId()))) mapper.purgeById(record.getId());
        }
        Path root = properties.getDirectory().toAbsolutePath().normalize();
        if (!Files.isDirectory(root)) return;
        try (var files = Files.list(root)) {
            var candidates =
                    files.filter(value -> isResultId(value.getFileName().toString())).iterator();
            int removed = 0;
            while (candidates.hasNext() && removed < 100) {
                Path path = candidates.next();
                if (Files.getLastModifiedTime(path, LinkOption.NOFOLLOW_LINKS)
                                .toInstant()
                                .isBefore(
                                        Instant.now()
                                                .minusSeconds(properties.getTtlHours() * 3600L))
                        && mapper.selectById(path.getFileName().toString()) == null) {
                    if (removeFiles(path)) removed++;
                }
            }
        } catch (IOException exception) {
            log.warn("Failed to clean orphan analysis results", exception);
        }
    }

    private void requireLive(ResultSnapshotPo record) {
        if (!record.getExpiresAt().isAfter(LocalDateTime.now())) throw unavailable();
    }

    private Path directory(String resultId) {
        if (!isResultId(resultId))
            throw BusinessException.of(ErrorCode.BAD_REQUEST, "Invalid result_id.");
        return properties.getDirectory().toAbsolutePath().normalize().resolve(resultId);
    }

    private boolean isResultId(String resultId) {
        if (resultId == null) return false;
        try {
            return UUID.fromString(resultId).toString().equals(resultId);
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private boolean removeFiles(Path directory) {
        try {
            FileSystemUtils.deleteRecursively(directory);
            return true;
        } catch (IOException exception) {
            log.warn("Failed to clean analysis result {}", directory.getFileName(), exception);
            return false;
        }
    }

    private BusinessException unavailable() {
        return BusinessException.of(
                ErrorCode.BAD_REQUEST,
                "Result has expired or is unavailable. Execute the source query again for a new"
                        + " Result ID.");
    }

    private BusinessException limitExceeded() {
        return BusinessException.of(
                ErrorCode.BAD_REQUEST,
                "Result exceeds configured row or file size limits. Filter or aggregate the data.");
    }
}
