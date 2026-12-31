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
package io.github.malonetalk.service.permission;

import io.github.malonetalk.model.bo.AccessScope;
import io.github.malonetalk.model.bo.UserContextBo;

/** 会话归属业务契约；实现与事务边界位于 impl 包。 */
public interface SessionOwnershipService {

    /** 根据会话 read-all 权限计算全量或本人可见范围；调用入口仍须检查会话读取权限，资产读取不能沿用全量范围。 */
    AccessScope readScope(UserContextBo user);

    /** 按调用方已授权的 scope 检查数据库会话归属；本人范围内不存在或不属于本人的会话统一返回资源不存在。 */
    void requireOwnership(AccessScope scope, String sessionId);
}
