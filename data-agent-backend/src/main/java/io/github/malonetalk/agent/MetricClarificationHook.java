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
package io.github.malonetalk.agent;

import io.agentscope.core.hook.Hook;
import io.agentscope.core.hook.HookEvent;
import io.agentscope.core.hook.PostReasoningEvent;
import io.agentscope.core.hook.PreReasoningEvent;
import io.agentscope.core.message.ContentBlock;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.message.ToolUseBlock;
import io.github.malonetalk.common.ToolCallConstants;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.service.metric.MetricClarificationService;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;

/** Binds metric questions before the same message is emitted, saved and executed. */
@RequiredArgsConstructor
final class MetricClarificationHook implements Hook {
    private final ToolCallContext context;
    private final MetricClarificationService clarification;

    private List<Msg> retryMessages = List.of();

    @Override
    public <T extends HookEvent> Mono<T> onEvent(T event) {
        if (event instanceof PreReasoningEvent before && !retryMessages.isEmpty()) {
            // 仅补充下一次模型请求，避免恢复指令写入会话历史或展示给用户。
            var input = new ArrayList<>(before.getInputMessages());
            input.addAll(retryMessages);
            before.setInputMessages(input);
        } else if (event instanceof PostReasoningEvent after
                && after.getReasoningMessage() != null) {
            prepare(after);
        }
        return Mono.just(event);
    }

    private void prepare(PostReasoningEvent event) {
        Msg message = event.getReasoningMessage();
        var question =
                message.getContentBlocks(ToolUseBlock.class).stream()
                        .filter(tool -> ToolCallConstants.ASK_USER.equals(tool.getName()))
                        .findFirst();
        if (question.isEmpty()) {
            retryMessages = List.of();
            return;
        }
        // 同一轮只允许一次连续纠正，避免模型反复提问导致无限重试。
        if (!retryMessages.isEmpty())
            throw BusinessErrorBuilder.forType(ErrorType.METRIC_CLARIFICATION_REQUIRED)
                    .toException();
        var tool = question.get();
        var prompt = clarification.prepareQuestion(context, tool.getId());
        if (prompt.isEmpty()) return;
        var next = prompt.get();
        if (next.retryLookup()) {
            // 撤回整批未执行的调用，避免残留无对应结果的工具调用或提前执行数据操作。
            retryMessages = buildRetryMessages(tool, next.text());
            event.setReasoningMessage(null);
            event.gotoReasoning();
            return;
        }
        replaceQuestion(event, tool, next.text());
    }

    /** 用配对的调用和结果告知模型提问未发出，用户可编辑的指标 key 始终作为工具数据传递。 */
    private List<Msg> buildRetryMessages(ToolUseBlock tool, String instruction) {
        var text = TextBlock.builder().text("未发出提问。" + instruction).build();
        var result = ToolResultBlock.of(tool.getId(), tool.getName(), text);
        return List.of(
                Msg.builder().role(MsgRole.ASSISTANT).content(tool).build(),
                Msg.builder().role(MsgRole.TOOL).content(result).build());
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
