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
import io.github.malonetalk.exception.LoginAttemptException;
import io.github.malonetalk.model.bo.InviteCodeBo;
import io.github.malonetalk.model.bo.LoginBo;
import io.github.malonetalk.model.bo.SysUserBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.bo.UserInfoBo;
import io.github.malonetalk.model.converter.UserConverter;
import io.github.malonetalk.model.dto.RegisterDto;
import io.github.malonetalk.model.dto.SetupAdminDto;
import io.github.malonetalk.service.permission.AuthenticationService;
import io.github.malonetalk.service.permission.InviteCodeService;
import io.github.malonetalk.service.permission.PermissionService;
import io.github.malonetalk.service.permission.SysRoleService;
import io.github.malonetalk.service.permission.SysUserService;
import io.github.malonetalk.spi.lock.KeyedLock;
import io.github.malonetalk.utils.JwtUtils;
import io.github.malonetalk.utils.LogValueUtils;
import io.github.malonetalk.utils.PasswordUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 验证本地账号凭据并签发登录结果；HTTP 响应模型由入口转换。 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AuthenticationServiceImpl implements AuthenticationService {
    private final SysUserService users;
    private final SysRoleService roles;
    private final InviteCodeService inviteCodes;
    private final PermissionService permissions;
    private final JwtUtils jwtUtil;
    private final UserConverter converter;
    private final LoginAttemptLimiter loginAttemptLimiter;
    private final KeyedLock keyedLock;

    /** 先检查登录失败限流，再统一校验账号、密码和状态；成功后才签发 token 并记录成功日志。 */
    @Override
    public LoginBo login(String username, String password, String clientIp, String userAgent) {
        String attemptKey = loginAttemptLimiter.key(username, clientIp);
        long retryAfterSeconds = loginAttemptLimiter.retryAfterSeconds(attemptKey);
        if (retryAfterSeconds > 0) {
            throw loginFailure(ErrorType.LOGIN_RATE_LIMITED, 0, retryAfterSeconds);
        }
        SysUserBo user = users.findByUsername(username);
        boolean credentialsValid =
                user != null
                        && user.getPasswordHash() != null
                        && PasswordUtils.verify(password, user.getPasswordHash());
        if (!credentialsValid) {
            throw loginFailure(attemptKey, ErrorType.INVALID_CREDENTIALS);
        }
        if (!Integer.valueOf(1).equals(user.getStatus())) {
            throw loginFailure(attemptKey, ErrorType.ACCOUNT_DISABLED);
        }
        if (Boolean.FALSE.equals(user.getLocalLoginEnabled())) {
            throw BusinessErrorBuilder.forType(ErrorType.LOCAL_LOGIN_DISABLED).toException();
        }
        loginAttemptLimiter.reset(attemptKey);
        int tokenVersion = user.getTokenVersion() == null ? 0 : user.getTokenVersion();
        String token = jwtUtil.generate(user.getId(), tokenVersion);
        log.info(
                "User login succeeded: userId={}, ip={}, userAgent={}",
                user.getId(),
                LogValueUtils.identifier(clientIp),
                LogValueUtils.identifier(userAgent));
        return new LoginBo(token, userInfo(converter.toContextBoFromBo(user)));
    }

    /** 第三方身份已绑定到本地账号时签发同样格式的 JWT；账号禁用时拒绝，不增加密码失败计数。 */
    @Override
    public LoginBo loginByThirdParty(
            Integer userId, String provider, String clientIp, String userAgent) {
        SysUserBo user = users.findById(userId);
        if (user == null) {
            throw BusinessErrorBuilder.forType(ErrorType.UNAUTHORIZED).toException();
        }
        if (!Integer.valueOf(1).equals(user.getStatus())) {
            throw BusinessErrorBuilder.forType(ErrorType.ACCOUNT_DISABLED).toException();
        }
        int tokenVersion = user.getTokenVersion() == null ? 0 : user.getTokenVersion();
        String token = jwtUtil.generate(user.getId(), tokenVersion);
        log.info(
                "Third-party login succeeded: userId={}, provider={}, ip={}, userAgent={}",
                user.getId(),
                LogValueUtils.identifier(provider),
                LogValueUtils.identifier(clientIp),
                LogValueUtils.identifier(userAgent));
        return new LoginBo(token, userInfo(converter.toContextBoFromBo(user)));
    }

    /** 记录一次登录失败，达到阈值后以限流错误返回锁定倒计时。 */
    private LoginAttemptException loginFailure(String attemptKey, ErrorType failureType) {
        LoginAttemptLimiter.FailureOutcome outcome = loginAttemptLimiter.recordFailure(attemptKey);
        if (outcome.retryAfterSeconds() > 0) {
            return loginFailure(ErrorType.LOGIN_RATE_LIMITED, 0, outcome.retryAfterSeconds());
        }
        return loginFailure(failureType, outcome.remainingAttempts(), 0);
    }

    private LoginAttemptException loginFailure(
            ErrorType errorType, int remainingAttempts, long retryAfterSeconds) {
        return new LoginAttemptException(
                BusinessErrorBuilder.forType(errorType).build(),
                remainingAttempts,
                retryAfterSeconds);
    }

    /** 首次初始化使用应用互斥锁覆盖事务提交；已有用户时在锁外和锁内各快速拒绝一次。 */
    @Override
    public SysUserBo setupInitialAdmin(SetupAdminDto dto) {
        if (users.initialized()) {
            throw alreadyInitialized();
        }
        return keyedLock.withLock(
                AuthMethodLockKeys.SETUP_INITIAL_ADMIN,
                () -> {
                    if (users.initialized()) {
                        throw alreadyInitialized();
                    }
                    SysUserBo user =
                            users.createInitialSuperAdmin(
                                    dto.username(), dto.password(), dto.displayName());
                    log.info("Initial super admin created: userId={}", user.getId());
                    return user;
                });
    }

    /** 消费邀请码并创建本地账号；用户名冲突等异常会使邀请码次数更新一并回滚。 */
    @Transactional
    @Override
    public SysUserBo register(RegisterDto dto) {
        InviteCodeBo invite = inviteCodes.consumeByCode(dto.inviteCode());
        SysUserBo user =
                users.createRegisteredUser(
                        invite.roleId(), dto.username(), dto.password(), dto.displayName());
        log.info(
                "User registered by invite: userId={}, inviteId={}, roleId={}",
                user.getId(),
                invite.id(),
                invite.roleId());
        return user;
    }

    private RuntimeException alreadyInitialized() {
        return BusinessErrorBuilder.forType(ErrorType.SYSTEM_ALREADY_INITIALIZED)
                .message("系统已完成初始化")
                .toException();
    }

    /** 读取当前有效权限，不将角色授权快照写入长期有效的 token。 */
    @Override
    public UserInfoBo userInfo(UserContextBo user) {
        String roleName = roles.findName(user.roleId()).orElse(null);
        return new UserInfoBo(user, roleName, permissions.codes(user));
    }
}
