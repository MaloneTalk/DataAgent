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
package io.github.malonetalk.controller;

import io.github.malonetalk.annotation.LoginRequired;
import io.github.malonetalk.model.converter.UserConverter;
import io.github.malonetalk.model.dto.ChangePasswordDto;
import io.github.malonetalk.model.dto.LoginDto;
import io.github.malonetalk.model.dto.RegisterDto;
import io.github.malonetalk.model.dto.SetupAdminDto;
import io.github.malonetalk.model.holder.UserContextHolder;
import io.github.malonetalk.model.vo.BooleanVo;
import io.github.malonetalk.model.vo.LoginVo;
import io.github.malonetalk.model.vo.SetupStatusVo;
import io.github.malonetalk.model.vo.UserInfoVo;
import io.github.malonetalk.model.vo.UserVo;
import io.github.malonetalk.service.permission.AuthenticationService;
import io.github.malonetalk.service.permission.SysUserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 认证接口：登录 / 邀请码注册 / 当前用户 / 改密码。
 *
 * <p>登录失败统一返回 401 + "用户名或密码错误"，避免用户名枚举；账号禁用单独提示。
 */
@RestController
@Slf4j
@AllArgsConstructor
@RequestMapping("/api/auth")
@LoginRequired
public class AuthController {

    private final AuthenticationService authentication;
    private final SysUserService sysUserService;
    private final UserContextHolder userContextHolder;
    private final UserConverter userConverter;

    @PostMapping("/login")
    public LoginVo login(@Valid @RequestBody LoginDto dto, HttpServletRequest request) {
        var login =
                authentication.login(
                        dto.username(),
                        dto.password(),
                        request.getRemoteAddr(),
                        request.getHeader("User-Agent"));
        return new LoginVo(
                login.token(),
                userConverter.toInfoVo(login.user().user(), login.user().permissions()));
    }

    /** 查询系统是否需要首次初始化超级管理员；公开接口，由前端引导进入初始化页。 */
    @GetMapping("/setup-status")
    public SetupStatusVo setupStatus() {
        return new SetupStatusVo(sysUserService.initialized());
    }

    /** 仅在系统没有任何用户时创建第一个超级管理员；完成后由用户自行登录。 */
    @PostMapping("/setup")
    public UserVo setup(@Valid @RequestBody SetupAdminDto dto) {
        return userConverter.toVo(authentication.setupInitialAdmin(dto));
    }

    /** 公开邀请码注册；成功后不签发 token，由用户自行登录验证初始密码。 */
    @PostMapping("/register")
    public UserVo register(@Valid @RequestBody RegisterDto dto) {
        return userConverter.toVo(authentication.register(dto));
    }

    @GetMapping("/me")
    @LoginRequired(allowWhenPasswordChangeRequired = true)
    public UserInfoVo me() {
        var info = authentication.userInfo(userContextHolder.checkAndGet());
        return userConverter.toInfoVo(info.user(), info.permissions());
    }

    @PostMapping("/change-password")
    @LoginRequired(allowWhenPasswordChangeRequired = true)
    public BooleanVo changePassword(@Valid @RequestBody ChangePasswordDto dto) {
        Integer userId = userContextHolder.checkAndGet().userId();
        sysUserService.changePassword(userId, dto.oldPassword(), dto.newPassword());
        return BooleanVo.TRUE;
    }
}
