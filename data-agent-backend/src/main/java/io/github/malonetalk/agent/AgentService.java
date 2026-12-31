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

import io.github.malonetalk.model.bo.ChatCommandBo;
import io.github.malonetalk.model.bo.ChatStreamEvent;
import reactor.core.publisher.Flux;

/** 对话运行时入口，统一管理执行取消与事件流生命周期。 */
public interface AgentService {
    /** 校验会话归属后取消指定执行，等待执行资源结束由取消服务负责。 */
    void cancel(int userId, String sessionId, String executionId);

    /** 启动一轮已登记会话的流式对话，传播追踪上下文并在结束时保存记忆及证据。 */
    Flux<ChatStreamEvent> chatStream(ChatCommandBo command);
}
