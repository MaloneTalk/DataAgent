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
package io.github.malonetalk.helper.session;

import io.agentscope.core.agent.Event;
import io.agentscope.core.agent.EventType;
import io.agentscope.core.message.ContentBlock;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ThinkingBlock;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.message.ToolUseBlock;
import io.github.malonetalk.enums.ChatStreamEventType;
import io.github.malonetalk.model.bo.ChatStreamEvent;
import io.github.malonetalk.model.bo.ChatStreamEvent.ToolCallInfo;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/** 将运行时事件组织为聊天流事件，并按工具类型分派结果展示。 */
@Slf4j
@Component
@AllArgsConstructor
public class SessionEventHelper {

    private final List<ToolResultHandler> toolResultHandlers;

    /** 根据事件类型渲染思考、正文、工具调用及结束标志，保留消息关联信息。 */
    public List<ChatStreamEvent> map(Event event) {
        Msg msg = event.getMessage();
        String messageId = msg.getId();
        boolean isLast = event.isLast();
        logEvent(event, msg, messageId, isLast);

        if (event.getType() == EventType.SUMMARY) {
            return handleSummary(msg, messageId, isLast);
        } else if (event.getType() == EventType.REASONING && isLast) {
            return handleReasoningLast(msg, messageId, isLast);
        } else {
            return handleContentBlocks(event.getType(), msg, messageId, isLast);
        }
    }

    private List<ChatStreamEvent> handleContentBlocks(
            EventType eventType, Msg msg, String messageId, boolean isLast) {
        return msg.getContent().stream()
                .map(block -> convertBlock(block, eventType, messageId, isLast))
                .filter(Objects::nonNull)
                .toList();
    }

    private void logEvent(Event event, Msg msg, String messageId, boolean isLast) {
        log.info(
                "Event received: type={}, isLast={}, msgId={}, contentBlocks={}, blockTypes={}",
                event.getType(),
                isLast,
                messageId,
                msg.getContent().size(),
                msg.getContent().stream().map(b -> b.getClass().getSimpleName()).toList());
    }

    private List<ChatStreamEvent> handleSummary(Msg msg, String messageId, boolean isLast) {
        String text = extractAllText(msg);
        if (!StringUtils.hasText(text)) {
            return List.of();
        }
        return List.of(
                ChatStreamEvent.builder()
                        .type(ChatStreamEventType.SUMMARY)
                        .messageId(messageId)
                        .isLast(isLast)
                        .content(text)
                        .build());
    }

    private List<ChatStreamEvent> handleReasoningLast(Msg msg, String messageId, boolean isLast) {
        List<ChatStreamEvent> results = new ArrayList<>();
        for (ContentBlock block : msg.getContent()) {
            if (block instanceof ToolUseBlock tub) {
                results.add(
                        ChatStreamEvent.builder()
                                .type(ChatStreamEventType.TOOL_CALL)
                                .messageId(messageId)
                                .isLast(isLast)
                                .toolCall(
                                        new ToolCallInfo(
                                                tub.getId(), tub.getName(), tub.getInput()))
                                .build());
            }
        }
        if (results.isEmpty()) {
            results.add(
                    ChatStreamEvent.builder()
                            .type(ChatStreamEventType.TEXT)
                            .messageId(messageId)
                            .isLast(isLast)
                            .build());
        }
        return Collections.unmodifiableList(results);
    }

    private ChatStreamEvent convertBlock(
            ContentBlock block, EventType eventType, String messageId, boolean isLast) {
        if (block instanceof ThinkingBlock tb) {
            return convertThinking(tb, messageId, isLast);
        } else if (block instanceof ToolUseBlock tub) {
            // ponytail: REASONING streams tool calls incrementally; the isLast
            // REASONING event emits the complete call in handleReasoningLast,
            // so skip partial blocks here instead of warning on them.
            if (eventType != EventType.REASONING) {
                return convertToolUse(tub, messageId, isLast);
            }
            return null;
        } else if (block instanceof ToolResultBlock trb) {
            return convertToolResult(trb, messageId, isLast);
        } else if (block instanceof TextBlock tb) {
            return convertText(tb, messageId, isLast);
        } else {
            log.warn("Unknown ContentBlock type: {}", block.getClass().getName());
            return null;
        }
    }

    private ChatStreamEvent convertThinking(ThinkingBlock tb, String messageId, boolean isLast) {
        String thinking = tb.getThinking();
        if (!StringUtils.hasText(thinking)) {
            return null;
        }
        return ChatStreamEvent.builder()
                .type(ChatStreamEventType.THINKING)
                .messageId(messageId)
                .isLast(isLast)
                .content(thinking)
                .build();
    }

    private ChatStreamEvent convertToolUse(ToolUseBlock tub, String messageId, boolean isLast) {
        // REASONING events already emit tool calls in the isLast branch above with
        // complete input. Skip incremental duplicates here to avoid emitting partial
        // (empty) tool arguments that the model hasn't finished generating yet.
        return ChatStreamEvent.builder()
                .type(ChatStreamEventType.TOOL_CALL)
                .messageId(messageId)
                .isLast(isLast)
                .toolCall(new ToolCallInfo(tub.getId(), tub.getName(), tub.getInput()))
                .build();
    }

    private ChatStreamEvent convertToolResult(
            ToolResultBlock trb, String messageId, boolean isLast) {
        String text = extractOutputText(trb);
        return toolResultHandlers.stream()
                .filter(handler -> handler.supports(trb, text))
                .findFirst()
                .map(handler -> handler.handle(trb, text, messageId, isLast))
                .orElseGet(() -> ToolResultHandler.defaultHandle(trb, text, messageId, isLast));
    }

    private ChatStreamEvent convertText(TextBlock tb, String messageId, boolean isLast) {
        String text = tb.getText();
        if (!StringUtils.hasText(text)) {
            return null;
        }
        return ChatStreamEvent.builder()
                .type(ChatStreamEventType.TEXT)
                .messageId(messageId)
                .isLast(isLast)
                .content(text)
                .build();
    }

    private String extractAllText(Msg msg) {
        return msg.getContent().stream()
                .map(
                        block -> {
                            if (block instanceof TextBlock tb) {
                                return tb.getText();
                            } else if (block instanceof ThinkingBlock tb) {
                                return tb.getThinking();
                            } else {
                                return null;
                            }
                        })
                .filter(StringUtils::hasText)
                .collect(Collectors.joining("\n"));
    }

    private String extractOutputText(ToolResultBlock trb) {
        return trb.getOutput().stream()
                .filter(block -> block instanceof TextBlock)
                .map(block -> (TextBlock) block)
                .map(TextBlock::getText)
                .filter(StringUtils::hasText)
                .collect(Collectors.joining("\n"));
    }
}
