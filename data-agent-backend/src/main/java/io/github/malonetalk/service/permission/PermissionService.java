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

import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.model.bo.UserContextBo;
import java.util.Set;

/** 功能权限业务契约；实现与事务边界位于 impl 包。 */
public interface PermissionService {

    /** 按用户 ID 加载当前账号身份及角色；账号不存在或已禁用时抛出未认证错误，供请求入口验证凭据。 */
    UserContextBo user(Integer userId);

    /** 按用户 ID 与会话版本加载当前账号身份；账号不存在、已禁用或版本不一致时抛出未认证错误。 */
    UserContextBo user(Integer userId, int tokenVersion);

    /** 读取角色当前有效的功能权限编码；超级管理员拥有全部权限，普通角色不能继承仅限超级管理员的权限。 */
    Set<String> codes(UserContextBo user);

    /** 判断已认证用户是否拥有指定功能权限；超级管理员直接允许，普通用户按当前角色授权判断。 */
    boolean has(UserContextBo user, PermissionEnum permission);

    /** 重新加载 userId 对应的有效账号并校验全部功能权限，返回可继续传入业务服务的用户上下文。 */
    UserContextBo require(Integer userId, PermissionEnum... permissions);

    /** 对已认证的用户上下文校验全部指定功能权限；缺少任一项时拒绝，不重新加载账号状态。 */
    void require(UserContextBo user, PermissionEnum... permissions);

    /** 校验传入操作者的超级管理员标识；普通管理员或仅有角色授权的用户均被拒绝。 */
    void requireSuperAdmin(UserContextBo user);

    /** 校验已认证用户至少拥有 permissions 中的一项当前有效权限；全部不满足或候选集合为空时拒绝操作。 */
    void requireAny(UserContextBo user, PermissionEnum... permissions);
}
