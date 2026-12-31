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

import io.github.malonetalk.model.bo.InviteCodeBo;
import io.github.malonetalk.model.po.SysInviteCodePo;
import io.github.malonetalk.model.vo.InviteCodeVo;
import org.mapstruct.Mapper;

/** 邀请码持久化对象、业务模型与 HTTP 响应之间的字段转换；不查询角色或判断权限。 */
@Mapper(componentModel = "spring")
public interface InviteCodeConverter {

    default InviteCodeBo toBo(SysInviteCodePo po, String roleName) {
        if (po == null) return null;
        return new InviteCodeBo(
                po.getId(),
                po.getCode(),
                po.getRoleId(),
                roleName,
                po.getMaxUses(),
                po.getUsedCount(),
                po.getExpireTime(),
                po.getStatus(),
                po.getCreateTime());
    }

    InviteCodeVo toVo(InviteCodeBo bo);
}
