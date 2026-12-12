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
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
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

/** 有行数和字节上限的本地快照文件存储，不负责数据库记录和访问权限。 */
@Service
@Slf4j
@RequiredArgsConstructor
public class ResultSnapshotFileStore {
    private static final Set<String> FORMATS = Set.of("csv", "xlsx", "json");
    private final ResultSnapshotProperties properties;
    private final ObjectMapper objectMapper;

    /** 先写临时文件，再发布完整文件名；调用方负责未发布数据库记录时的目录清理。 */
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

    public Path exportPath(String resultId, Optional<String> outputFormat) {
        String format =
                outputFormat
                        .filter(FORMATS::contains)
                        .orElseThrow(
                                () ->
                                        BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                                                .message("This result has no exported file.")
                                                .toException());
        Path file = directory(resultId).resolve("result." + format);
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS))
            throw BusinessErrorBuilder.forType(ErrorType.RESULT_UNAVAILABLE).toException();
        return file;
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
        try {
            FileSystemUtils.deleteRecursively(directory);
            return true;
        } catch (IOException exception) {
            log.warn("Failed to clean analysis result {}", directory.getFileName(), exception);
            return false;
        }
    }
}
