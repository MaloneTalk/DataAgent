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

import io.agentscope.core.message.ToolResultBlock;
import io.github.malonetalk.enums.ChatStreamEventType;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.ChatStreamEvent;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** 将 SDK 工具结果转换为通用会话事件；只读取已有元数据，不调用工具或业务服务。 */
@Component
public class SessionToolResultConverter {
    /** 保留工具关联和挂起状态；结构化失败补齐历史错误字段，供实时输出与历史回放共用。 */
    public ChatStreamEvent toEvent(
            ToolResultBlock block, String text, Optional<String> messageId, boolean isLast) {
        var event =
                ChatStreamEvent.builder()
                        .messageId(messageId.orElse(null))
                        .isLast(isLast)
                        // 失败事件也要保留工具关联及执行状态，供数据证据读取。
                        .toolResult(
                                new ChatStreamEvent.ToolResultInfo(
                                        block.getId(),
                                        block.getName(),
                                        text,
                                        block.isSuspended(),
                                        block.getMetadata()));
        Object errorCode = block.getMetadata().get("errorCode");
        Object message = block.getMetadata().get("message");
        if (errorCode instanceof String code && message instanceof String msg) {
            return withError(event, block.getMetadata(), code, msg).build();
        }
        return event.type(ChatStreamEventType.TOOL_RESULT).build();
    }

    /** 旧结果可能缺少状态与建议；未知业务码保留原文，缺失字段使用内部错误默认值。 */
    private ChatStreamEvent.ChatStreamEventBuilder withError(
            ChatStreamEvent.ChatStreamEventBuilder event,
            Map<String, Object> metadata,
            String code,
            String message) {
        ErrorType type =
                Arrays.stream(ErrorCode.values())
                        .filter(value -> value.name().equals(code))
                        .map(ErrorType::defaultFor)
                        .findFirst()
                        .orElse(ErrorType.INTERNAL_ERROR);
        var builder = BusinessErrorBuilder.forType(type).message(message);
        if (metadata.get("code") instanceof Number number) builder.code(number.intValue());
        if (metadata.get("hint") instanceof String hint) builder.hint(hint);
        var error = builder.build();
        return event.type(ChatStreamEventType.ERROR)
                .content(error.message())
                .code(error.code())
                .errorCode(code)
                .message(error.message())
                .hint(error.hint());
    }
}
