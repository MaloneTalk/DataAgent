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
package io.github.malonetalk.helper.session;

import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.model.bo.AccessScope;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.service.permission.PermissionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 只决定会话读取范围；不得用于扩大证据、下载等资产的可见范围。 */
@Component
@RequiredArgsConstructor
public class SessionAccessHelper {
    private final PermissionService permissions;

    /** 计算已授权入口的会话可见范围；read-all 可读全部，否则绑定本人，不替代接口读权限检查。 */
    public AccessScope readScope(UserContextBo user) {
        return permissions.has(user, PermissionEnum.ANALYSIS_SESSION_READ_ALL)
                ? AccessScope.all()
                : AccessScope.ownedBy(user.userId());
    }
}
