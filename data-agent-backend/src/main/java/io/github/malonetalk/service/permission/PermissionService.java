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
package io.github.malonetalk.service.permission;

import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.model.bo.UserContextBo;
import java.util.Set;

/** 功能权限业务契约；实现与事务边界位于 impl 包。 */
public interface PermissionService {

    /** 加载有效用户的权限上下文；不存在或已禁用时拒绝。 */
    UserContextBo user(Integer userId);

    /** 计算用户当前有效的权限编码集合。 */
    Set<String> codes(UserContextBo user);

    /** 判断用户是否拥有指定功能权限。 */
    boolean has(UserContextBo user, PermissionEnum permission);

    /** 要求用户具有列出的全部功能权限，否则拒绝操作。 */
    UserContextBo require(Integer userId, PermissionEnum... permissions);

    /** 要求用户具有列出的全部功能权限，否则拒绝操作。 */
    void require(UserContextBo user, PermissionEnum... permissions);

    /** 要求当前用户为超级管理员。 */
    void requireSuperAdmin(UserContextBo user);

    /** 要求用户至少具有列出的一个功能权限。 */
    void requireAny(UserContextBo user, PermissionEnum... permissions);
}
