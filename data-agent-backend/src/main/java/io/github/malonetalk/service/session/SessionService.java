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
package io.github.malonetalk.service.session;

import io.agentscope.core.message.Msg;
import io.agentscope.core.session.mysql.MysqlSession;
import io.github.malonetalk.model.bo.AccessScope;
import io.github.malonetalk.model.bo.SessionInfo;
import io.github.malonetalk.model.bo.TurnItem;
import java.util.List;
import java.util.Optional;

/** 会话生命周期业务契约；实现与事务边界位于 impl 包。 */
public interface SessionService {

    /** 生成 AgentScope 会话 ID 并登记当前用户归属。 */
    String createAgentScopeSession(int userId);

    /** 按调用方命名空间分配唯一会话 ID 并登记归属。 */
    String createSession(int userId, String agentCode, String externalSessionId);

    /** 在明确的可见范围内读取 SDK 原始消息，供内部处理使用。 */
    List<Msg> getSessionDebug(String sessionId, AccessScope scope);

    /** 在明确的可见范围内读取并转换会话历史。 */
    List<TurnItem> getSessionHistory(String sessionId, AccessScope scope);

    /** 查找会话最后一条用户消息 ID；不存在时返回 empty。 */
    Optional<String> getLatestUserMessageId(String sessionId);

    /** 更新会话活跃时间，仅在需要时初始化会话标题。 */
    void recordActivity(String sessionId, Optional<String> userInput);

    /** 校验可见范围后清理会话内容、证据、澄清状态和数据源绑定。 */
    void clearSession(String sessionId, AccessScope scope);

    /** 清空全部会话及关联状态；调用入口必须拥有全量删除权限。 */
    void clearAllSessions();

    /** 按明确的访问范围读取会话摘要，避免逐会话加载完整消息。 */
    List<SessionInfo> listSessions(AccessScope scope);

    /** 提供已配置的 SDK 会话存储，仅供运行时加载和保存消息使用。 */
    MysqlSession getSession();
}
