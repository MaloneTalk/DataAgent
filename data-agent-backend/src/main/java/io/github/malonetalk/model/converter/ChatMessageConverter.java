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
package io.github.malonetalk.model.converter;

import io.agentscope.core.message.ContentBlock;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ToolResultBlock;
import io.github.malonetalk.model.dto.ChatRequest.ToolResultInput;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** 将已授权、已处理澄清回复的聊天输入组装为 SDK 消息；不检查会话或调用工具。 */
@Component
public class ChatMessageConverter {
    /** 普通提问生成文本消息，续接回复生成 TOOL 消息并保留每项调用 ID 和工具名。 */
    public Msg toInputMessage(Optional<String> userInput, List<ToolResultInput> toolResults) {
        if (toolResults.isEmpty()) {
            return Msg.builder().textContent(userInput.orElse("")).build();
        }
        List<ContentBlock> blocks =
                toolResults.stream().<ContentBlock>map(this::toToolResultBlock).toList();
        return Msg.builder().role(MsgRole.TOOL).content(blocks).build();
    }

    private ToolResultBlock toToolResultBlock(ToolResultInput result) {
        return ToolResultBlock.builder()
                .id(result.toolCallId())
                .name(result.toolName())
                .output(TextBlock.builder().text(result.output()).build())
                .build();
    }
}
