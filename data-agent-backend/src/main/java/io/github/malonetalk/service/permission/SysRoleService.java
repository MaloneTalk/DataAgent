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

import io.github.malonetalk.model.bo.RoleBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.dto.RoleRequest;
import java.util.List;
import java.util.Optional;

/** 角色业务契约；实现与事务边界位于 impl 包。 */
public interface SysRoleService {

    /** 返回全部角色的名称和描述等业务信息，供角色管理及用户角色选择使用；入口负责读取或分配角色权限。 */
    List<RoleBo> listAll();

    /** 按角色 ID 查询角色名称，供当前用户信息展示；未分配角色或角色已删除时返回空。 */
    Optional<String> findName(Integer roleId);

    /** 检查角色名称未被占用后创建角色，返回持久化后的角色信息；新角色不自动获得功能或数据权限。 */
    RoleBo create(RoleRequest request);

    /** 校验源角色与名称后创建新角色，并在同一事务内复制源角色的功能权限、表范围和隐藏列。 */
    RoleBo copy(UserContextBo actor, Integer sourceRoleId, RoleRequest request);

    /** 要求角色存在且新名称未被其他角色占用，更新名称和描述后返回角色信息；不修改其授权。 */
    RoleBo update(Integer id, RoleRequest request);

    /** 返回指定角色下启用中的邀请码数量，供删除前确认；角色不存在时返回 404，入口负责角色删除权限。 */
    long countActiveInviteCodes(Integer id);

    /** 锁定角色并确认没有用户引用后清除授权并删除角色；存在启用邀请码时仅在 disableInviteCodes 为 true 时一并禁用，否则拒绝。 */
    void delete(Integer id, boolean disableInviteCodes);
}
