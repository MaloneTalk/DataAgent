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
import io.github.malonetalk.enums.ChatStreamEventType;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.helper.tool.ToolExceptionMapper;
import io.github.malonetalk.model.bo.ChatStreamEvent;
import java.util.Arrays;
import java.util.Map;
import org.springframework.stereotype.Component;

/** 将需要二次验证的工具挂起结果转换为专用事件，供前端弹窗后恢复原调用。 */
@Component
public class SecondFactorToolResultHandler implements ToolResultHandler {

    @Override
    public boolean supports(ToolResultBlock block, String text) {
        return block.isSuspended()
                && text != null
                && text.startsWith(ToolExceptionMapper.SECOND_FACTOR_SUSPEND_PREFIX);
    }

    @Override
    public ChatStreamEvent handle(
            ToolResultBlock block, String text, String messageId, boolean isLast) {
        String code =
                text.substring(ToolExceptionMapper.SECOND_FACTOR_SUSPEND_PREFIX.length()).trim();
        ErrorType type =
                Arrays.stream(ErrorCode.values())
                        .filter(value -> value.name().equals(code))
                        .map(ErrorType::defaultFor)
                        .findFirst()
                        .orElse(ErrorType.SECOND_FACTOR_REQUIRED);
        var error = BusinessErrorBuilder.forType(type).build();
        return ChatStreamEvent.builder()
                .type(ChatStreamEventType.SECOND_FACTOR_REQUIRED)
                .messageId(messageId)
                .isLast(isLast)
                .content(error.message())
                .code(error.code())
                .errorCode(error.errorCode().name())
                .message(error.message())
                .hint(error.hint())
                .toolCall(
                        new ChatStreamEvent.ToolCallInfo(block.getId(), block.getName(), Map.of()))
                .build();
    }
}
