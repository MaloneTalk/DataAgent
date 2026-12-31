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

import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.properties.ResultSnapshotProperties;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 使用会话标识的固定摘要隔离文件，原始会话标识不参与路径拼接。 */
@Component
@RequiredArgsConstructor
public class SessionResultPaths {
    private final ResultSnapshotProperties properties;

    public Path root() {
        return properties.getDirectory().toAbsolutePath().normalize();
    }

    public Path sessionDirectory(String sessionId) {
        if (sessionId == null || sessionId.isBlank())
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("A session ID is required for analysis results.")
                    .toException();
        try {
            byte[] digest =
                    MessageDigest.getInstance("SHA-256")
                            .digest(sessionId.getBytes(StandardCharsets.UTF_8));
            return root().resolve("sessions").resolve(HexFormat.of().formatHex(digest));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    public Path resultDirectory(String sessionId, String resultId) {
        requireResultId(resultId);
        return sessionDirectory(sessionId).resolve("results").resolve(resultId);
    }

    public Path chartFile(String sessionId, String resultId) {
        requireResultId(resultId);
        return sessionDirectory(sessionId).resolve("charts").resolve(resultId + ".json");
    }

    public boolean isResultId(String resultId) {
        if (resultId == null) return false;
        try {
            return UUID.fromString(resultId).toString().equals(resultId);
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private void requireResultId(String resultId) {
        if (!isResultId(resultId))
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("Invalid result_id.")
                    .toException();
    }
}
