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
package io.github.malonetalk.model.bo;

import io.agentscope.core.message.Msg;
import java.util.Optional;

/** 已完成授权和续接校验的运行时输入；userText 仅用于更新普通提问的会话摘要。 */
public record PreparedChatTurnBo(
        ToolCallContext context,
        Msg message,
        String answerId,
        Optional<String> userText,
        Optional<SecondFactorResumeBo> secondFactorResume) {

    public PreparedChatTurnBo {
        secondFactorResume = secondFactorResume == null ? Optional.empty() : secondFactorResume;
    }
}
