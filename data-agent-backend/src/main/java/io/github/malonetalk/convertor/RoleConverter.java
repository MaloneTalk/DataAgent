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
package io.github.malonetalk.convertor;

import io.github.malonetalk.model.bo.RoleBo;
import io.github.malonetalk.model.po.SysRole;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface RoleConverter {

    io.github.malonetalk.model.vo.RoleResponse toVo(io.github.malonetalk.model.bo.RoleBo value);

    io.github.malonetalk.model.vo.TablePermissionResponse toVo(
            io.github.malonetalk.model.bo.TablePermissionBo value);

    io.github.malonetalk.model.vo.ColumnPermissionResponse toVo(
            io.github.malonetalk.model.bo.ColumnPermissionBo value);

    RoleBo toResponse(SysRole role);
}
