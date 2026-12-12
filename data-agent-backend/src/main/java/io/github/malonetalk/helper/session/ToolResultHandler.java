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

import io.agentscope.core.message.ToolResultBlock;
import io.github.malonetalk.enums.ChatStreamEventType;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.ChatStreamEvent;
import java.util.Arrays;
import java.util.Map;

/** 按工具结果选择展示策略，将 SDK 结果块转换为会话事件，不重新执行工具业务。 */
public interface ToolResultHandler {

    /** 判断当前结果是否由此策略处理；调用方据此选择后续的事件转换逻辑。 */
    boolean supports(ToolResultBlock block, String text);

    /** 将匹配的工具结果转换为会话事件，并沿用调用方提供的消息标识和结束标记。 */
    ChatStreamEvent handle(ToolResultBlock block, String text, String messageId, boolean isLast);

    /** 识别结构化错误并补全旧会话缺少的状态码和建议；普通结果保留输出、挂起状态及元数据。 */
    static ChatStreamEvent defaultHandle(
            ToolResultBlock block, String text, String messageId, boolean isLast) {
        Object errorCode = block.getMetadata().get("errorCode");
        Object message = block.getMetadata().get("message");
        if (errorCode instanceof String code && message instanceof String msg) {
            return errorEvent(block.getMetadata(), code, msg)
                    .messageId(messageId)
                    .isLast(isLast)
                    // 数据证据仍需关联失败的工具调用，并读取 success=false 等执行状态。
                    .toolResult(
                            new ChatStreamEvent.ToolResultInfo(
                                    block.getId(),
                                    block.getName(),
                                    text,
                                    block.isSuspended(),
                                    block.getMetadata()))
                    .build();
        }
        return ChatStreamEvent.builder()
                .type(ChatStreamEventType.TOOL_RESULT)
                .messageId(messageId)
                .isLast(isLast)
                .toolResult(
                        new ChatStreamEvent.ToolResultInfo(
                                block.getId(),
                                block.getName(),
                                text,
                                block.isSuspended(),
                                block.getMetadata()))
                .build();
    }

    /** 历史结果可能只有业务码和消息；未知业务码保留原值，但使用内部错误的安全默认建议。 */
    private static ChatStreamEvent.ChatStreamEventBuilder errorEvent(
            Map<String, Object> metadata, String code, String message) {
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
        return ChatStreamEvent.builder()
                .type(ChatStreamEventType.ERROR)
                .content(error.message())
                .code(error.code())
                .errorCode(code)
                .message(error.message())
                .hint(error.hint());
    }
}
