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
package io.github.malonetalk.model.bo;

import io.github.malonetalk.model.dto.ChatRequest;
import java.util.List;
import java.util.Optional;
import lombok.Builder;

@Builder
public record ChatCommandBo(
        int userId,
        String sessionId,
        String message,
        List<ChatRequest.ToolResultInput> toolResults,
        List<Integer> datasourceIds,
        Optional<String> executionId,
        Optional<String> stepUpToken,
        String resumeToolCallId,
        String resumeToolName) {

    public ChatCommandBo {
        stepUpToken = stepUpToken == null ? Optional.empty() : stepUpToken;
    }
}
