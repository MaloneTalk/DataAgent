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
package io.github.malonetalk.service.permission.impl;

import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.mapper.UserSessionMapper;
import io.github.malonetalk.model.bo.AccessScope;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.service.permission.PermissionService;
import io.github.malonetalk.service.permission.SessionOwnershipService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** 按数据库归属记录校验访问，不读取消息，也不依赖完整会话生命周期。 */
@Service
@RequiredArgsConstructor
public class SessionOwnershipServiceImpl implements SessionOwnershipService {
    private final UserSessionMapper userSessionMapper;
    private final PermissionService permissions;

    @Override
    public AccessScope readScope(UserContextBo user) {
        return permissions.has(user, PermissionEnum.ANALYSIS_SESSION_READ_ALL)
                ? AccessScope.all()
                : AccessScope.ownedBy(user.userId());
    }

    /** All 必须由上层授权策略明确选择；单用户范围对不存在和非本人会话统一返回未找到。 */
    @Override
    public void requireOwnership(AccessScope scope, String sessionId) {
        if (scope.userId().isPresent()
                && !userSessionMapper.exists(scope.userId().orElseThrow(), sessionId)) {
            throw BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND).toException();
        }
    }
}
