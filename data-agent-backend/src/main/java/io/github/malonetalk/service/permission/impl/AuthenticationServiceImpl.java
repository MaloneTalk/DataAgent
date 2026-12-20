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
package io.github.malonetalk.service.permission.impl;

import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.InviteCodeBo;
import io.github.malonetalk.model.bo.LoginBo;
import io.github.malonetalk.model.bo.SysUserBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.bo.UserInfoBo;
import io.github.malonetalk.model.converter.UserConverter;
import io.github.malonetalk.model.dto.RegisterDto;
import io.github.malonetalk.service.permission.AuthenticationService;
import io.github.malonetalk.service.permission.InviteCodeService;
import io.github.malonetalk.service.permission.PermissionService;
import io.github.malonetalk.service.permission.SysUserService;
import io.github.malonetalk.utils.JwtUtils;
import io.github.malonetalk.utils.PasswordUtils;
import java.util.Optional;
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
    private final InviteCodeService inviteCodes;
    private final PermissionService permissions;
    private final JwtUtils jwtUtil;
    private final UserConverter converter;

    /** 统一处理账号不存在、无本地密码和密码错误，校验状态后才签发 token。 */
    @Override
    public LoginBo login(String username, String password) {
        SysUserBo user =
                Optional.ofNullable(users.findByUsername(username))
                        .filter(
                                value ->
                                        Optional.ofNullable(value.getPasswordHash())
                                                .filter(
                                                        hash ->
                                                                PasswordUtils.verify(
                                                                        password, hash))
                                                .isPresent())
                        .orElseThrow(
                                () ->
                                        BusinessErrorBuilder.forType(ErrorType.UNAUTHORIZED)
                                                .message("用户名或密码错误")
                                                .toException());
        if (!Integer.valueOf(1).equals(user.getStatus())) {
            throw BusinessErrorBuilder.forType(ErrorType.UNAUTHORIZED)
                    .message("账号已禁用，请联系管理员")
                    .toException();
        }
        return new LoginBo(
                jwtUtil.generate(user.getId()), userInfo(converter.toContextBoFromBo(user)));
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

    /** 读取当前有效权限，不将角色授权快照写入长期有效的 token。 */
    @Override
    public UserInfoBo userInfo(UserContextBo user) {
        return new UserInfoBo(user, permissions.codes(user));
    }
}
