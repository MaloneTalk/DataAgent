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

import io.agentscope.core.agent.Event;
import io.agentscope.core.agent.EventType;
import io.agentscope.core.message.ContentBlock;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ThinkingBlock;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.message.ToolUseBlock;
import io.github.malonetalk.enums.ChatStreamEventType;
import io.github.malonetalk.model.bo.ChatStreamEvent;
import io.github.malonetalk.model.bo.ChatStreamEvent.ToolCallInfo;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/** SDK 事件到会话协议的纯转换；工具结果的业务处理由调用方选择 Handler 后完成。 */
@Slf4j
@Component
public class SessionEventConverter {
    /** 合并摘要中的正文和思考文本，忽略空白内容，保持原块顺序及消息标识。 */
    public List<ChatStreamEvent> toSummary(Event event) {
        String text =
                event.getMessage().getContent().stream()
                        .map(this::summaryText)
                        .flatMap(Optional::stream)
                        .collect(Collectors.joining("\n"));
        return textEvent(ChatStreamEventType.SUMMARY, text, event).stream().toList();
    }

    /** 推理结束时一次输出完整工具参数；无工具调用时保留原有空正文结束事件。 */
    public List<ChatStreamEvent> toCompletedReasoning(Event event) {
        List<ChatStreamEvent> events = new ArrayList<>();
        for (ContentBlock block : event.getMessage().getContent()) {
            if (block instanceof ToolUseBlock tool) events.add(toolCall(tool, event));
        }
        if (events.isEmpty()) {
            events.add(baseEvent(ChatStreamEventType.TEXT, event).build());
        }
        return List.copyOf(events);
    }

    /** 转换正文、思考或完整工具调用；推理中的工具参数片段不输出，避免重复或空参数。 */
    public Optional<ChatStreamEvent> toContentEvent(ContentBlock block, Event event) {
        if (block instanceof ThinkingBlock thinking) {
            return textEvent(ChatStreamEventType.THINKING, thinking.getThinking(), event);
        }
        if (block instanceof TextBlock text) {
            return textEvent(ChatStreamEventType.TEXT, text.getText(), event);
        }
        if (block instanceof ToolUseBlock tool) {
            return event.getType() == EventType.REASONING
                    ? Optional.empty()
                    : Optional.of(toolCall(tool, event));
        }
        log.warn("Unknown ContentBlock type: {}", block.getClass().getName());
        return Optional.empty();
    }

    /** 提取实时工具输出中的非空白文本块，以换行连接；不解析业务前缀或查询结果内容。 */
    public String outputText(ToolResultBlock result) {
        return result.getOutput().stream()
                .filter(TextBlock.class::isInstance)
                .map(TextBlock.class::cast)
                .map(TextBlock::getText)
                .filter(StringUtils::hasText)
                .collect(Collectors.joining("\n"));
    }

    private Optional<String> summaryText(ContentBlock block) {
        if (block instanceof TextBlock text) {
            return Optional.ofNullable(text.getText()).filter(StringUtils::hasText);
        }
        if (block instanceof ThinkingBlock thinking) {
            return Optional.ofNullable(thinking.getThinking()).filter(StringUtils::hasText);
        }
        return Optional.empty();
    }

    private Optional<ChatStreamEvent> textEvent(
            ChatStreamEventType type, String text, Event source) {
        return Optional.ofNullable(text)
                .filter(StringUtils::hasText)
                .map(content -> baseEvent(type, source).content(content).build());
    }

    private ChatStreamEvent toolCall(ToolUseBlock tool, Event source) {
        return baseEvent(ChatStreamEventType.TOOL_CALL, source)
                .toolCall(new ToolCallInfo(tool.getId(), tool.getName(), tool.getInput()))
                .build();
    }

    private ChatStreamEvent.ChatStreamEventBuilder baseEvent(
            ChatStreamEventType type, Event source) {
        return ChatStreamEvent.builder()
                .type(type)
                .messageId(source.getMessage().getId())
                .isLast(source.isLast());
    }
}
