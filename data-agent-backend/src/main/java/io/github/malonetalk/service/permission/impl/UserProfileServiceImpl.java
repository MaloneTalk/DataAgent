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

import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.mapper.SysUserMapper;
import io.github.malonetalk.model.bo.UserInfoBo;
import io.github.malonetalk.model.po.SysUserPo;
import io.github.malonetalk.service.permission.AuthenticationService;
import io.github.malonetalk.service.permission.PermissionService;
import io.github.malonetalk.service.permission.ThirdPartyIdentityService;
import io.github.malonetalk.service.permission.UserProfileService;
import io.github.malonetalk.spi.lock.KeyedLock;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@AllArgsConstructor
@Slf4j
public class UserProfileServiceImpl implements UserProfileService {

    private final SysUserMapper sysUserMapper;
    private final PermissionService permissions;
    private final AuthenticationService authentication;
    private final ThirdPartyIdentityService identityService;
    private final KeyedLock keyedLock;
    private final TransactionTemplate transactionTemplate;

    @Override
    public UserInfoBo updateDisplayName(Integer userId, String displayName) {
        SysUserPo user = requireUser(userId);
        SysUserPo patch = new SysUserPo();
        patch.setId(user.getId());
        patch.setDisplayName(displayName);
        sysUserMapper.updateById(patch);
        log.info("Profile display name updated: userId={}", user.getId());
        return currentInfo(userId);
    }

    @Override
    public UserInfoBo updateLocalLoginEnabled(Integer userId, boolean enabled) {
        // 锁定必须覆盖事务提交，避免与解绑、平台停用等入口并发破坏“至少一种登录方式”不变量。
        UserInfoBo info =
                keyedLock.withLock(
                        AuthMethodLockKeys.LOGIN_METHOD,
                        () -> {
                            transactionTemplate.executeWithoutResult(
                                    tx -> {
                                        SysUserPo user = requireUser(userId);
                                        if (!enabled
                                                && !identityService.hasEnabledBinding(
                                                        user.getId())) {
                                            throw BusinessErrorBuilder.forType(
                                                            ErrorType
                                                                    .LOCAL_LOGIN_LAST_METHOD_REQUIRED)
                                                    .toException();
                                        }
                                        SysUserPo patch = new SysUserPo();
                                        patch.setId(user.getId());
                                        patch.setLocalLoginEnabled(enabled);
                                        sysUserMapper.updateById(patch);
                                    });
                            log.info(
                                    "Profile local login setting updated: userId={}, enabled={}",
                                    userId,
                                    enabled);
                            return currentInfo(userId);
                        });
        return info;
    }

    private SysUserPo requireUser(Integer userId) {
        SysUserPo user = userId == null ? null : sysUserMapper.selectById(userId);
        if (user == null) {
            throw BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                    .message("用户不存在")
                    .toException();
        }
        return user;
    }

    /** 从持久化状态重新加载资料，避免返回请求上下文中的旧显示名或旧登录开关。 */
    private UserInfoBo currentInfo(Integer userId) {
        return authentication.userInfo(permissions.user(userId));
    }
}
