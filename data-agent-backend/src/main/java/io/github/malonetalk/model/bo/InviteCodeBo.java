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
package io.github.malonetalk.model.bo;

import java.time.LocalDateTime;

/** 邀请码业务信息；roleName 在角色已删除等无法解析场景下为空。 */
public record InviteCodeBo(
        Integer id,
        String code,
        Integer roleId,
        String roleName,
        Integer maxUses,
        Integer usedCount,
        LocalDateTime expireTime,
        Integer status,
        LocalDateTime createTime) {}
