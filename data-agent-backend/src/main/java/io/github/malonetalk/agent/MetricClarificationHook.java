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
package io.github.malonetalk.agent;

import io.agentscope.core.hook.Hook;
import io.agentscope.core.hook.HookEvent;
import io.agentscope.core.hook.PostReasoningEvent;
import io.agentscope.core.message.ContentBlock;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.ToolUseBlock;
import io.github.malonetalk.common.ToolCallConstants;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.service.metric.MetricClarificationService;
import java.util.ArrayList;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;

/** Binds metric questions before the same message is emitted, saved and executed. */
@RequiredArgsConstructor
final class MetricClarificationHook implements Hook {
    private final ToolCallContext context;
    private final MetricClarificationService clarification;

    @Override
    public <T extends HookEvent> Mono<T> onEvent(T event) {
        if (event instanceof PostReasoningEvent after && after.getReasoningMessage() != null) {
            var question =
                    after.getReasoningMessage().getContentBlocks(ToolUseBlock.class).stream()
                            .filter(tool -> ToolCallConstants.ASK_USER.equals(tool.getName()))
                            .findFirst();
            if (question.isPresent()) {
                var tool = question.get();
                clarification
                        .prepareQuestion(context, tool.getId())
                        .ifPresent(text -> replaceQuestion(after, tool, text));
            }
        }
        return Mono.just(event);
    }

    private void replaceQuestion(PostReasoningEvent event, ToolUseBlock tool, String question) {
        var message = event.getReasoningMessage();
        var replacement =
                ToolUseBlock.builder()
                        .id(tool.getId())
                        .name(tool.getName())
                        .input(Map.of("question", question))
                        .metadata(tool.getMetadata())
                        .build();
        // 当前组只能绑定一次提问，避免同一批的后续提问覆盖已展示的问题标识。
        var content = new ArrayList<ContentBlock>();
        for (var block : message.getContent()) {
            if (block == tool) content.add(replacement);
            else if (!(block instanceof ToolUseBlock other)
                    || !ToolCallConstants.ASK_USER.equals(other.getName())) content.add(block);
        }
        event.setReasoningMessage(
                Msg.builder()
                        .id(message.getId())
                        .name(message.getName())
                        .role(message.getRole())
                        .content(content)
                        .metadata(message.getMetadata())
                        .timestamp(message.getTimestamp())
                        .build());
    }
}
