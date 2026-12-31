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
package io.github.malonetalk.service.session;

import io.agentscope.core.message.Msg;
import io.agentscope.core.session.mysql.MysqlSession;
import io.github.malonetalk.model.bo.AccessScope;
import io.github.malonetalk.model.bo.SessionInfo;
import io.github.malonetalk.model.bo.TurnItem;
import io.github.malonetalk.model.bo.UserContextBo;
import java.util.List;
import java.util.Optional;

/** 会话生命周期业务契约；实现与事务边界位于 impl 包。 */
public interface SessionService {

    /** 为已认证的 userId 分配 AgentScope 会话 ID，绑定指定模型配置并登记归属；调用入口负责聊天使用权限。 */
    String createAgentScopeSession(int userId, Integer modelConfigId);

    /** 按 agentCode、userId 及可选外部会话标识分配唯一 ID，绑定模型并登记归属；碰撞时重试，外部标识不授予会话访问权。 */
    String createSession(
            int userId, String agentCode, String externalSessionId, Integer modelConfigId);

    /** 查询会话绑定的模型配置 ID；仅做归属记录的读取，调用方必须先完成会话归属校验。 */
    Integer getSessionModelConfigId(String sessionId);

    /** 按调用方已授权的 scope 校验会话归属后返回 SDK 原始消息；消息存储尚未创建时返回空列表，入口另须校验调试权限。 */
    List<Msg> getSessionDebug(String sessionId, AccessScope scope);

    /** 按 scope 校验会话可见性并返回按轮次整理的历史；图表等结果以实际 viewer 身份重新授权，read-all 不允许借用原所有者权限。 */
    List<TurnItem> getSessionHistory(String sessionId, AccessScope scope, UserContextBo viewer);

    /** 从已授权会话的历史中倒序查找最后一条用户消息 ID；无用户消息或没有 ID 时返回 empty，本方法不另做归属检查。 */
    Optional<String> getLatestUserMessageId(String sessionId);

    /** 更新已授权会话的最近活跃时间；提供非空 userInput 时截取前 30 个字符作为首次标题候选，不覆盖已有标题。 */
    void recordActivity(String sessionId, Optional<String> userInput);

    /** 按已授权的 scope 检查归属后删除会话消息、证据、澄清状态、数据源绑定和归属记录；调用入口负责相应删除权限。 */
    void clearSession(String sessionId, AccessScope scope);

    /** 遍历 SDK 存储中的全部会话并清理消息、证据、澄清、绑定和归属记录；调用入口必须先检查会话全量删除权限。 */
    void clearAllSessions();

    /** 按调用方已授权的 scope 返回会话摘要及绑定数据源名称；不加载完整消息，空范围结果返回空列表。 */
    List<SessionInfo> listSessions(AccessScope scope);

    /** 提供已配置的 SDK 会话存储，仅供运行时加载和保存消息使用。 */
    MysqlSession getSession();
}
