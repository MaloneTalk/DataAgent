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

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.malonetalk.config.properties.ResultSnapshotProperties;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.ChartSnapshotBo;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 独立存放无数据行的图表描述；访问授权由图表业务层执行，不依赖会话 metadata。 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ChartSnapshotFileStore {
    private static final long MAX_DESCRIPTOR_BYTES = 256 * 1024;
    private final ResultSnapshotProperties properties;
    private final ObjectMapper objectMapper;

    /** 先完成临时文件写入再发布，防止并发读取到半份图表描述。 */
    public void save(ChartSnapshotBo snapshot) {
        Path target = path(snapshot.resultId());
        Path temporary = null;
        try {
            Files.createDirectories(target.getParent());
            temporary =
                    Files.createTempFile(target.getParent(), snapshot.resultId() + "-", ".part");
            objectMapper.writeValue(temporary.toFile(), snapshot);
            if (Files.size(temporary) > MAX_DESCRIPTOR_BYTES)
                throw BusinessErrorBuilder.forType(ErrorType.RESULT_LIMIT_EXCEEDED).toException();
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporary, target);
            }
        } catch (IOException exception) {
            throw BusinessErrorBuilder.forType(ErrorType.OPERATION_FAILED)
                    .message("Failed to save chart snapshot.")
                    .cause(exception)
                    .toException();
        } finally {
            if (temporary != null) remove(temporary);
        }
    }

    /** 仅按规范 UUID 读取有限大小的普通文件；找不到时允许调用方检查旧版会话引用。 */
    public Optional<ChartSnapshotBo> find(String resultId) {
        if (!isResultId(resultId)) return Optional.empty();
        Path file = path(resultId);
        try {
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) return Optional.empty();
            return Optional.of(read(file));
        } catch (NoSuchFileException exception) {
            return Optional.empty();
        } catch (IOException exception) {
            throw BusinessErrorBuilder.forType(ErrorType.OPERATION_FAILED)
                    .message("Failed to read chart snapshot.")
                    .cause(exception)
                    .toException();
        }
    }

    /** 按描述有效期删除图表，遗留临时文件和损坏文件超过配置 TTL 后清理。 */
    @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
    public void cleanExpired() {
        Path directory = directory();
        if (!Files.isDirectory(directory)) return;
        try (var files = Files.list(directory)) {
            files.filter(file -> Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS))
                    .forEach(this::removeExpired);
        } catch (IOException exception) {
            log.warn("Failed to scan chart snapshots", exception);
        }
    }

    private void removeExpired(Path file) {
        String name = file.getFileName().toString();
        boolean descriptor =
                name.endsWith(".json") && isResultId(name.substring(0, name.length() - 5));
        boolean pending =
                name.endsWith(".part") && name.length() > 41 && isResultId(name.substring(0, 36));
        if (!descriptor && !pending) return;
        try {
            if (descriptor) {
                try {
                    if (!read(file).expiresAt().isAfter(LocalDateTime.now())) remove(file);
                    return;
                } catch (IOException exception) {
                    // 损坏描述不能参与展示；保留一个 TTL，随后按文件年龄回收。
                    log.warn("Invalid chart snapshot {}", name, exception);
                }
            }
            if (Files.getLastModifiedTime(file, LinkOption.NOFOLLOW_LINKS)
                    .toInstant()
                    .isBefore(Instant.now().minusSeconds(properties.getTtlHours() * 3600L))) {
                remove(file);
            }
        } catch (IOException | RuntimeException exception) {
            log.warn("Failed to clean chart snapshot {}", name, exception);
        }
    }

    private ChartSnapshotBo read(Path file) throws IOException {
        if (Files.size(file) > MAX_DESCRIPTOR_BYTES)
            throw new IOException("Chart snapshot is too large.");
        ChartSnapshotBo snapshot = objectMapper.readValue(file.toFile(), ChartSnapshotBo.class);
        if (snapshot == null
                || snapshot.expiresAt() == null
                || snapshot.spec() == null
                || snapshot.sessionId() == null
                || snapshot.userId() <= 0
                || !isResultId(snapshot.resultId())
                || !isResultId(snapshot.sourceResultId())
                || !file.getFileName().toString().equals(snapshot.resultId() + ".json")) {
            throw new IOException("Invalid chart snapshot metadata.");
        }
        return snapshot;
    }

    private Path path(String resultId) {
        if (!isResultId(resultId))
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("Invalid chart result_id.")
                    .toException();
        return directory().resolve(resultId + ".json");
    }

    private Path directory() {
        return properties.getDirectory().toAbsolutePath().normalize().resolve("charts");
    }

    private boolean isResultId(String resultId) {
        if (resultId == null) return false;
        try {
            return UUID.fromString(resultId).toString().equals(resultId);
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private void remove(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException exception) {
            log.warn("Failed to remove chart snapshot file {}", file.getFileName(), exception);
        }
    }
}
