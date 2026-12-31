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
package io.github.malonetalk.helper.session;

import io.agentscope.core.message.ToolResultBlock;
import io.github.malonetalk.common.ToolCallConstants;
import io.github.malonetalk.enums.ChatStreamEventType;
import io.github.malonetalk.model.bo.ChatStreamEvent;
import io.github.malonetalk.model.bo.ChatStreamEvent.ToolCallInfo;
import java.util.Map;
import org.springframework.stereotype.Component;

/** 将已挂起的用户澄清调用呈现为问题事件，供流式展示和历史回放复用。 */
@Component
public class AskUserToolResultHandler implements ToolResultHandler {

    /** 仅接管处于挂起状态的 ask_user 结果，其他工具结果继续由其他策略处理。 */
    @Override
    public boolean supports(ToolResultBlock block, String text) {
        return block.isSuspended() && ToolCallConstants.ASK_USER.equals(block.getName());
    }

    /** 保留澄清调用标识并生成问题事件，用户回复可据此关联到原工具调用。 */
    @Override
    public ChatStreamEvent handle(
            ToolResultBlock block, String text, String messageId, boolean isLast) {
        return ChatStreamEvent.builder()
                .type(ChatStreamEventType.QUESTION)
                .messageId(messageId)
                .isLast(isLast)
                .content(text)
                .toolCall(new ToolCallInfo(block.getId(), block.getName(), Map.of()))
                .build();
    }
}
