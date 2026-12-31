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

import io.github.malonetalk.model.bo.SessionDatasourceBinding;
import io.github.malonetalk.model.bo.UserContextBo;
import java.util.List;

/** 会话数据源绑定契约；调用方先校验会话及数据源访问范围，实现负责原子替换和显式操作者审计。 */
public interface SessionDatasourceService {
    /** 读取指定会话保存的数据源 ID，供续接时恢复会话范围；不验证数据源是否仍启用或用户是否仍有授权。 */
    List<Integer> findDatasourceIds(String sessionId);

    /** 在同一事务内清除旧绑定并保存新绑定，显式将 user 写为创建人与修改人；空集合表示清空，调用方须先完成范围授权。 */
    void replaceSessionDatasources(
            String sessionId, List<Integer> datasourceIds, UserContextBo user);

    /** 删除指定会话的全部数据源绑定，供会话清理流程调用；不删除数据源本身，调用方须先校验会话删除权限。 */
    void deleteBySessionId(String sessionId);

    /** 为已授权的会话 ID 批量读取绑定和数据源展示名称，供会话列表组装；空集合返回空列表，不退化为全量查询。 */
    List<SessionDatasourceBinding> listBindingsWithDatasourceName(List<String> sessionIds);
}
