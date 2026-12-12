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

import io.github.malonetalk.infrastructure.execution.ChatExecutionRegistry.Execution;
import io.github.malonetalk.model.bo.ChatCommandBo;
import io.github.malonetalk.model.bo.PreparedChatTurnBo;

/** 对话执行前的授权和输入准备能力，不启动模型推理。 */
public interface ChatTurnPreparationService {
    /** 校验用户、数据源及续接回复，返回可以交给 Agent 执行的上下文与消息。 */
    PreparedChatTurnBo prepare(ChatCommandBo command, Execution execution);
}
