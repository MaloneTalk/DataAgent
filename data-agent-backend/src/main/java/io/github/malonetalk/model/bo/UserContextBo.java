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
import lombok.Builder;

@Builder
public record UserContextBo(
        Integer userId,
        String username,
        String displayName,
        Integer roleId,
        Boolean superAdmin,
        Boolean mustChangePassword,
        Boolean localLoginEnabled,
        LocalDateTime createTime) {

    /** 仅在本地登录启用时才要求修改密码；重新启用本地登录后原始标记自动恢复生效。 */
    public boolean passwordChangeRequired() {
        return Boolean.TRUE.equals(mustChangePassword) && !Boolean.FALSE.equals(localLoginEnabled);
    }
}
