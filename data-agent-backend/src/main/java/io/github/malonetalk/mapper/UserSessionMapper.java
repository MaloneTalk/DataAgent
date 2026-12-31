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
package io.github.malonetalk.mapper;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.github.malonetalk.model.bo.SessionSummaryBo;
import io.github.malonetalk.model.po.UserSessionPo;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface UserSessionMapper extends AuditableMapper<UserSessionPo> {

    /** 首次访问声明归属并绑定模型；主键冲突静默忽略。 */
    int insertIgnore(
            @Param("userId") int userId,
            @Param("sessionId") String sessionId,
            @Param("modelConfigId") Integer modelConfigId);

    /** 查询会话绑定的模型配置 ID；老会话可能返回 null。 */
    default Integer selectModelConfigId(String sessionId) {
        UserSessionPo session = selectById(sessionId);
        return session == null ? null : session.getModelConfigId();
    }

    /** 查询指定用户是否拥有该会话，用于归属校验。 */
    default boolean exists(int userId, String sessionId) {
        return exists(
                Wrappers.<UserSessionPo>lambdaQuery()
                        .eq(UserSessionPo::getUserId, userId)
                        .eq(UserSessionPo::getSessionId, sessionId));
    }

    /** 只查询本人会话 ID。未指定候选范围时查询全部本人会话。 */
    default List<String> selectSessionIdsByUserId(int userId, List<String> candidates) {
        return selectObjs(
                Wrappers.<UserSessionPo>lambdaQuery()
                        .select(UserSessionPo::getSessionId)
                        .eq(UserSessionPo::getUserId, userId)
                        .in(!candidates.isEmpty(), UserSessionPo::getSessionId, candidates));
    }

    /** 查询有消息的聊天会话摘要；null 用户表示管理员全量可见。 */
    List<SessionSummaryBo> selectSummaries(@Param("userId") Integer userId);

    /** 保存首条用户消息标题，并更新最近活跃时间。 */
    int updateActivity(@Param("sessionId") String sessionId, @Param("title") String title);

    /** 删除指定会话的归属记录。 */
    default int deleteBySessionId(String sessionId) {
        return delete(
                Wrappers.<UserSessionPo>lambdaQuery().eq(UserSessionPo::getSessionId, sessionId));
    }
}
