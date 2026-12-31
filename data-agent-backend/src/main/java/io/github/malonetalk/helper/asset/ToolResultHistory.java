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
package io.github.malonetalk.helper.asset;

import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.ToolResultBlock;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.util.StringUtils;

/** Pure lookup of successful tool references in a conversation. */
public final class ToolResultHistory {
    private ToolResultHistory() {}

    public static ToolResultBlock find(
            String resultId, String metadataKey, List<Msg> messages, Set<String> names) {
        if (StringUtils.hasText(resultId)) {
            for (Msg message : messages) {
                if (message.getRole() != MsgRole.TOOL) continue;
                for (var content : message.getContent()) {
                    if (content instanceof ToolResultBlock block
                            && names.contains(block.getName())
                            && !block.getMetadata().containsKey("errorCode")
                            && (!"execute_python".equals(block.getName())
                                    || Boolean.TRUE.equals(block.getMetadata().get("success")))
                            && block.getMetadata().get(metadataKey) instanceof Map<?, ?> snapshot
                            && resultId.equals(snapshot.get("resultId"))) {
                        return block;
                    }
                }
            }
        }
        throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                .message(
                        "Result not found in this conversation. Execute the source tool first and"
                                + " use its Result ID.")
                .toException();
    }
}
