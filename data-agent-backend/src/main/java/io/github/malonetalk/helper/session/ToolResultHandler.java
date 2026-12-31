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
import io.github.malonetalk.model.bo.ChatStreamEvent;

/** 按工具结果选择展示策略，将 SDK 结果块转换为会话事件，不重新执行工具业务。 */
public interface ToolResultHandler {

    /** 判断当前结果是否由此策略处理；调用方据此选择后续的事件转换逻辑。 */
    boolean supports(ToolResultBlock block, String text);

    /** 将匹配的工具结果转换为会话事件，并沿用调用方提供的消息标识和结束标记。 */
    ChatStreamEvent handle(ToolResultBlock block, String text, String messageId, boolean isLast);
}
