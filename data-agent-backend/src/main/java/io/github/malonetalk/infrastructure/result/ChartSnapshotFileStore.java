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

import com.fasterxml.jackson.databind.ObjectMapper;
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
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** 按会话存放无数据行的图表描述；访问授权由图表业务层执行，不依赖会话 metadata。 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ChartSnapshotFileStore {
    private static final long MAX_DESCRIPTOR_BYTES = 256 * 1024;
    private final SessionResultPaths paths;
    private final ObjectMapper objectMapper;

    /** 先完成临时文件写入再发布，防止并发读取到半份图表描述。 */
    public void save(ChartSnapshotBo snapshot) {
        Path target = paths.chartFile(snapshot.sessionId(), snapshot.resultId());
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

    /** 优先读取当前会话目录；旧目录描述也必须匹配当前会话，用户归属由 Service 校验。 */
    public Optional<ChartSnapshotBo> find(String sessionId, String resultId) {
        if (!paths.isResultId(resultId)) return Optional.empty();
        var stored = findFile(paths.chartFile(sessionId, resultId));
        if (stored.isPresent()) {
            return stored.filter(snapshot -> sessionId.equals(snapshot.sessionId()));
        }
        return findFile(paths.root().resolve("charts").resolve(resultId + ".json"))
                .filter(snapshot -> sessionId.equals(snapshot.sessionId()));
    }

    /** 仅读取有限大小的普通描述文件；缺失时允许业务层兼容旧会话内联引用。 */
    private Optional<ChartSnapshotBo> findFile(Path file) {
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

    private ChartSnapshotBo read(Path file) throws IOException {
        if (Files.size(file) > MAX_DESCRIPTOR_BYTES)
            throw new IOException("Chart snapshot is too large.");
        ChartSnapshotBo snapshot = objectMapper.readValue(file.toFile(), ChartSnapshotBo.class);
        if (snapshot == null
                || snapshot.spec() == null
                || snapshot.sessionId() == null
                || snapshot.sessionId().isBlank()
                || snapshot.userId() <= 0
                || !paths.isResultId(snapshot.resultId())
                || !paths.isResultId(snapshot.sourceResultId())
                || !file.getFileName().toString().equals(snapshot.resultId() + ".json")) {
            throw new IOException("Invalid chart snapshot metadata.");
        }
        return snapshot;
    }

    private void remove(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException exception) {
            log.error("Failed to remove chart snapshot file {}", file.getFileName(), exception);
        }
    }
}
