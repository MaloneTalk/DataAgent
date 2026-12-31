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

import io.agentscope.core.agent.Event;
import io.agentscope.core.agent.EventType;
import io.agentscope.core.message.ContentBlock;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.ToolResultBlock;
import io.github.malonetalk.model.bo.ChatStreamEvent;
import io.github.malonetalk.model.converter.SessionEventConverter;
import io.github.malonetalk.model.converter.SessionToolResultConverter;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** 编排运行时事件展示：普通内容交给 Converter，工具结果按业务 Handler 选择处理方式。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SessionEventHelper {
    private final List<ToolResultHandler> toolResultHandlers;
    private final SessionEventConverter events;
    private final SessionToolResultConverter toolResults;

    /** 保持 SDK 事件顺序；仅工具 Handler 可以补充报告等业务内容，字段映射委托给 Converter。 */
    public List<ChatStreamEvent> map(Event event) {
        logEvent(event);
        if (event.getType() == EventType.SUMMARY) return events.toSummary(event);
        if (event.getType() == EventType.REASONING && event.isLast()) {
            return events.toCompletedReasoning(event);
        }
        return event.getMessage().getContent().stream()
                .map(block -> renderBlock(block, event))
                .flatMap(Optional::stream)
                .toList();
    }

    private Optional<ChatStreamEvent> renderBlock(ContentBlock block, Event event) {
        if (block instanceof ToolResultBlock result) {
            return Optional.of(renderToolResult(result, event));
        }
        return events.toContentEvent(block, event);
    }

    private ChatStreamEvent renderToolResult(ToolResultBlock result, Event source) {
        String text = events.outputText(result);
        String messageId = source.getMessage().getId();
        return toolResultHandlers.stream()
                .filter(handler -> handler.supports(result, text))
                .findFirst()
                .map(handler -> handler.handle(result, text, messageId, source.isLast()))
                .orElseGet(
                        () ->
                                toolResults.toEvent(
                                        result,
                                        text,
                                        Optional.ofNullable(messageId),
                                        source.isLast()));
    }

    private void logEvent(Event event) {
        Msg message = event.getMessage();
        log.info(
                "Event received: type={}, isLast={}, msgId={}, contentBlocks={}, blockTypes={}",
                event.getType(),
                event.isLast(),
                message.getId(),
                message.getContent().size(),
                message.getContent().stream()
                        .map(block -> block.getClass().getSimpleName())
                        .toList());
    }
}
