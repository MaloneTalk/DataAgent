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

import com.baomidou.mybatisplus.core.metadata.IPage;
import io.github.malonetalk.model.bo.ColumnPermissionBo;
import io.github.malonetalk.model.bo.RoleCapabilityLogBo;
import io.github.malonetalk.model.bo.RoleDataScopeBo;
import io.github.malonetalk.model.bo.TablePermissionBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.dto.BaseBatchQueryDto;
import io.github.malonetalk.model.dto.RoleDataScopeDto;
import io.github.malonetalk.model.dto.SaveColumnPermissionRequest;
import io.github.malonetalk.model.dto.SaveTablePermissionRequest;
import java.util.List;
import java.util.Set;

/** 角色授权业务契约；实现与事务边界位于 impl 包。 */
public interface RolePermissionService {

    /** 按操作时间倒序分页查询指定角色的功能权限变更快照。 */
    IPage<RoleCapabilityLogBo> getCapabilityLogs(Integer roleId, BaseBatchQueryDto query);

    /** 先确认角色存在，再返回已授予该角色的功能权限编码集合，供角色授权页面回显。 */
    Set<String> getCapabilities(Integer roleId);

    /** 仅允许超级管理员 actor 替换角色的功能权限；拒绝未知或仅限超级管理员的编码，空集合表示撤销全部授权。 */
    void saveCapabilities(UserContextBo actor, Integer roleId, Set<String> codes);

    /** 返回角色已授予的表及对应数据源，供授权配置回显；不追加当前操作者的数据范围过滤。 */
    List<TablePermissionBo> getPermissions(Integer roleId);

    /**
     * 读取角色在指定数据源的完整权限和保存版本，仅限超级管理员。
     * @param actor 当前授权管理员
     * @param roleId 目标角色
     * @param datasourceId 目标数据源
     * @return 表白名单、隐藏列、行权限、可用的过滤字段类型和授权版本
     */
    RoleDataScopeBo getDataScope(UserContextBo actor, Integer roleId, Integer datasourceId);

    /** 仅限超级管理员 actor 按当前版本原子替换指定数据源下完整的表、列和行权限。 */
    void saveDataScope(UserContextBo actor, Integer roleId, RoleDataScopeDto request);

    /** 仅允许超级管理员 actor 缩减表白名单，保留仍授权表的列和行限制。 */
    void savePermissions(UserContextBo actor, Integer roleId, SaveTablePermissionRequest request);

    /** 仅允许超级管理员 actor 为已授权表替换隐藏列；拒绝未知或重复列，不修改其他表的授权与列限制。 */
    void saveColumnPermissions(
            UserContextBo actor, Integer roleId, SaveColumnPermissionRequest request);

    /** 返回角色在指定数据源下按表配置的隐藏列，用于列权限回显；没有配置时返回空列表。 */
    List<ColumnPermissionBo> getColumnPermissions(Integer roleId, Integer datasourceId);

    /** 将源角色的功能权限、表范围、隐藏列和行权限复制到目标角色，写入新角色的权限变更记录；不复制源角色本身。 */
    void copyGrants(UserContextBo actor, Integer sourceRoleId, Integer targetRoleId);

    /** 为角色删除流程清除该角色的功能权限、表白名单、隐藏列和行权限；调用方负责角色存在性、用户引用检查及删除授权。 */
    void deleteByRoleId(Integer roleId);
}
