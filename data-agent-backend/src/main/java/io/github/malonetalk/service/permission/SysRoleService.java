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

import io.github.malonetalk.model.bo.RoleBo;
import io.github.malonetalk.model.dto.RoleRequest;
import java.util.List;

/** 角色业务契约；实现与事务边界位于 impl 包。 */
public interface SysRoleService {

    /** 读取全部业务记录。 */
    List<RoleBo> listAll();

    /** 校验业务输入并创建角色记录。 */
    RoleBo create(RoleRequest request);

    /** 校验业务约束并更新角色记录。 */
    RoleBo update(Integer id, RoleRequest request);

    /** 检查关联约束后删除角色记录。 */
    void delete(Integer id);
}
