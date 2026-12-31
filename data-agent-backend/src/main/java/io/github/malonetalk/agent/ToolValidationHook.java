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

import io.agentscope.core.hook.ActingEvent;
import io.agentscope.core.hook.Hook;
import io.agentscope.core.hook.HookEvent;
import io.agentscope.core.hook.PostActingEvent;
import io.agentscope.core.hook.PreActingEvent;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.tool.ToolValidator;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorHints;
import io.github.malonetalk.exception.ErrorMessages;
import io.github.malonetalk.exception.ErrorResponse;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.helper.tool.ToolExceptionMapper;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;

/** 用 SDK 自身的参数规则识别调用失败，并在结果入记忆前补全错误契约；每轮 Agent 独立持有。 */
@RequiredArgsConstructor
final class ToolValidationHook implements Hook {
    private final ToolExceptionMapper errors;
    private final Map<String, ErrorResponse> rejectedCalls = new HashMap<>();

    /** 记录可确定的工具查找或参数错误；执行后同时更新流事件和模型记忆，保留 SDK 的拒绝执行流程。 */
    @Override
    public <T extends HookEvent> Mono<T> onEvent(T event) {
        if (event instanceof PreActingEvent acting) {
            validate(acting)
                    .ifPresent(error -> rejectedCalls.put(acting.getToolUse().getId(), error));
        } else if (event instanceof PostActingEvent acting) {
            Optional.ofNullable(rejectedCalls.remove(acting.getToolUse().getId()))
                    .filter(ignored -> !acting.getToolResult().isSuspended())
                    .ifPresent(error -> replaceResult(acting, error));
        }
        return Mono.just(event);
    }

    private Optional<ErrorResponse> validate(ActingEvent event) {
        var call = event.getToolUse();
        var tool = Optional.ofNullable(event.getToolkit().getTool(call.getName()));
        if (tool.isEmpty()) {
            return Optional.of(
                    BusinessErrorBuilder.forType(ErrorType.TOOL_NOT_FOUND)
                            .message(ErrorMessages.TOOL_NOT_FOUND.formatted(call.getName()))
                            .hint(ErrorHints.SDK_TOOL_NOT_FOUND)
                            .build());
        }
        // SDK 在注入上下文和预置参数之前验证原输入；复用同一入口，避免维护第二套 schema 规则。
        return Optional.ofNullable(
                        ToolValidator.validateInput(
                                call.getContent(), tool.orElseThrow().getParameters()))
                .map(
                        reason ->
                                BusinessErrorBuilder.forType(ErrorType.VALIDATION_FAILED)
                                        .message(
                                                ErrorMessages.TOOL_SCHEMA_INVALID.formatted(
                                                        call.getName(), reason))
                                        .hint(ErrorHints.TOOL_SCHEMA_INVALID)
                                        .build());
    }

    private void replaceResult(PostActingEvent event, ErrorResponse error) {
        var failure = errors.failure(error);
        var call = event.getToolUse();
        ToolResultBlock result =
                ToolResultBlock.of(
                        call.getId(),
                        call.getName(),
                        TextBlock.builder().text(failure.text()).build(),
                        failure.metadata());
        event.setToolResult(result);
        // AgentScope 1.0.11 在通知 Hook 前已构建消息，仅修改结果块不会更新模型下一轮读取的记忆。
        Msg message = event.getToolResultMsg();
        event.setToolResultMsg(
                Msg.builder()
                        .id(message.getId())
                        .name(message.getName())
                        .role(message.getRole())
                        .content(result)
                        .metadata(message.getMetadata())
                        .timestamp(message.getTimestamp())
                        .build());
    }
}
