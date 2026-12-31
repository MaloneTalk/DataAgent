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
package io.github.malonetalk.service.asset;

import io.github.malonetalk.model.bo.QuerySnapshotBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.UserContextBo;
import java.util.Set;
import java.util.function.Consumer;

/** Rechecks current source permissions for result parsing and downloads. */
public interface ResultAccessService {
    /**
     * 根据指定用户当前可访问的数据源构造会话工具上下文，供下载时重验来源权限使用。
     * 此处仅组装用户、会话和数据源范围，不检查会话归属；下载没有聊天取消句柄。
     */
    ToolCallContext context(String sessionId, UserContextBo user);

    /**
     * 为已校验归属的执行证据重验当前来源权限和 JOIN 规则。截断只限制结果复用，不影响执行事实。
     * @param user 本次操作的当前用户
     * @param datasourceIds 当前用户可用的数据源范围
     * @return 仅用于本次请求的校验器，复用已核验的数据源，每条 SQL 仍独立授权
     */
    Consumer<QuerySnapshotBo> evidenceAuthorizer(UserContextBo user, Set<Integer> datasourceIds);

    /**
     * 重验来源数据源仍启用且在上下文范围内，并按当前表列权限、历史授权列和 JOIN 规则检查原 SQL。
     * 拒绝缺失授权列信息、权限已撤销或结果截断的快照；成功返回原快照，不执行 SQL 或读取数据行。
     * 会话归属和快照有效期由调用方先行检查。
     */
    QuerySnapshotBo authorize(QuerySnapshotBo snapshot, ToolCallContext context);
}
