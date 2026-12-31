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
import io.github.malonetalk.mapper.RoleCapabilityMapper;
import io.github.malonetalk.mapper.SysUserMapper;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.converter.UserConverter;
import io.github.malonetalk.service.permission.PermissionService;
import java.util.Arrays;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PermissionServiceImpl implements PermissionService {
    private final SysUserMapper sysUserMapper;
    private final RoleCapabilityMapper capabilityMapper;
    private final UserConverter userConverter;

    @Override
    public UserContextBo user(Integer userId) {
        return loadUser(userId, null);
    }

    /** 校验账号启用状态和 JWT 会话版本；版本不匹配说明密码已变更或旧 token 已失效。 */
    @Override
    public UserContextBo user(Integer userId, int tokenVersion) {
        return loadUser(userId, tokenVersion);
    }

    private UserContextBo loadUser(Integer userId, Integer tokenVersion) {
        return Optional.ofNullable(userId)
                .map(sysUserMapper::selectAuthProjection)
                .filter(user -> Integer.valueOf(1).equals(user.getStatus()))
                .filter(
                        user -> {
                            if (tokenVersion == null) {
                                return true;
                            }
                            int currentVersion =
                                    user.getTokenVersion() == null ? 0 : user.getTokenVersion();
                            return currentVersion == tokenVersion;
                        })
                .map(userConverter::toContextBo)
                .orElseThrow(
                        () -> BusinessErrorBuilder.forType(ErrorType.UNAUTHORIZED).toException());
    }

    @Override
    public Set<String> codes(UserContextBo user) {
        if (Boolean.TRUE.equals(user.superAdmin())) {
            return Arrays.stream(PermissionEnum.values())
                    .map(PermissionEnum::getCode)
                    .collect(Collectors.toUnmodifiableSet());
        }
        if (user.roleId() == null || user.roleId() == 0) return Set.of();
        return capabilityMapper.selectCodes(user.roleId()).stream()
                .filter(
                        code ->
                                PermissionEnum.fromCode(code)
                                        .filter(p -> !p.isSuperAdminOnly())
                                        .isPresent())
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public boolean has(UserContextBo user, PermissionEnum permission) {
        return Boolean.TRUE.equals(user.superAdmin()) || codes(user).contains(permission.getCode());
    }

    @Override
    public UserContextBo require(Integer userId, PermissionEnum... permissions) {
        UserContextBo user = user(userId);
        require(user, permissions);
        return user;
    }

    @Override
    public void require(UserContextBo user, PermissionEnum... permissions) {
        Set<String> codes = codes(user);
        for (PermissionEnum permission : permissions) {
            if (!codes.contains(permission.getCode())) {
                throw BusinessErrorBuilder.forType(ErrorType.FORBIDDEN)
                        .message("Missing permission: " + permission.getCode())
                        .toException();
            }
        }
    }

    @Override
    public void requireSuperAdmin(UserContextBo user) {
        if (!Boolean.TRUE.equals(user.superAdmin()))
            throw BusinessErrorBuilder.forType(ErrorType.FORBIDDEN).toException();
    }

    @Override
    public void requireAny(UserContextBo user, PermissionEnum... permissions) {
        Set<String> codes = codes(user);
        if (Arrays.stream(permissions).map(PermissionEnum::getCode).noneMatch(codes::contains)) {
            throw BusinessErrorBuilder.forType(ErrorType.FORBIDDEN)
                    .message("Missing required permission.")
                    .toException();
        }
    }
}
