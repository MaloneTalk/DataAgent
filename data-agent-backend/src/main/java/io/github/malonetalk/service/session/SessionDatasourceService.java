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

import io.github.malonetalk.model.bo.SessionDatasourceBinding;
import io.github.malonetalk.model.bo.UserContextBo;
import java.util.List;

/** 会话数据源绑定契约；访问范围由调用方先校验，实现负责原子替换和审计身份恢复。 */
public interface SessionDatasourceService {
    /** 读取会话已保存的数据源 ID，用于续接时恢复原范围。 */
    List<Integer> findDatasourceIds(String sessionId);

    /** 在同一事务内替换绑定，并将操作者传给审计填充器；退出时恢复原线程身份。 */
    void replaceSessionDatasources(
            String sessionId, List<Integer> datasourceIds, UserContextBo user);

    /** 删除指定会话的数据源绑定。 */
    void deleteBySessionId(String sessionId);

    /** 批量读取指定会话的绑定及展示名称；空集合不执行全量查询。 */
    List<SessionDatasourceBinding> listBindingsWithDatasourceName(List<String> sessionIds);
}
