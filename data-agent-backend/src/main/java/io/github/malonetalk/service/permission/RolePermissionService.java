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

import io.github.malonetalk.model.bo.ColumnPermissionBo;
import io.github.malonetalk.model.bo.TablePermissionBo;
import io.github.malonetalk.model.dto.RoleDataScopeDto;
import io.github.malonetalk.model.dto.SaveColumnPermissionRequest;
import io.github.malonetalk.model.dto.SaveTablePermissionRequest;
import java.util.List;
import java.util.Set;

/** 角色授权业务契约；实现与事务边界位于 impl 包。 */
public interface RolePermissionService {

    /** 读取角色拥有的功能权限编码。 */
    Set<String> getCapabilities(Integer roleId);

    /** 校验授予权限后，在同一事务内替换角色的功能权限集合。 */
    void saveCapabilities(Integer roleId, Set<String> codes);

    /** 按数据源汇总角色的表级授权。 */
    List<TablePermissionBo> getPermissions(Integer roleId);

    /** 在同一事务内替换角色的表白名单与对应隐藏列。 */
    void saveDataScope(Integer roleId, RoleDataScopeDto request);

    /** 替换指定数据源的表授权，并移除不再有效的隐藏列配置。 */
    void savePermissions(Integer roleId, SaveTablePermissionRequest request);

    /** 校验表已授权后替换该表的隐藏列配置。 */
    void saveColumnPermissions(Integer roleId, SaveColumnPermissionRequest request);

    /** 读取角色在指定数据源下的隐藏列配置。 */
    List<ColumnPermissionBo> getColumnPermissions(Integer roleId, Integer datasourceId);

    /** 在同一事务中清除角色的功能权限、表权限和列限制。 */
    void deleteByRoleId(Integer roleId);
}
