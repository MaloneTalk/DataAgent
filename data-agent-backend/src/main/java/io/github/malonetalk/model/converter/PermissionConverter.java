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
package io.github.malonetalk.model.converter;

import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.model.bo.PermissionPresetBo;
import io.github.malonetalk.model.vo.PermissionPresetVo;
import io.github.malonetalk.model.vo.PermissionVo;
import org.mapstruct.Mapper;

/** 权限目录与权限预设的字段映射；不执行授权判断。 */
@Mapper(componentModel = "spring")
public interface PermissionConverter {

    PermissionPresetVo toVo(PermissionPresetBo preset);

    default PermissionVo toVo(PermissionEnum permission) {
        return permission == null
                ? null
                : new PermissionVo(
                        permission.getCode(),
                        permission.getName(),
                        permission.getModule(),
                        permission.isSuperAdminOnly());
    }
}
