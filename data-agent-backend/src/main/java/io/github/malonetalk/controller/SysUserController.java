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
package io.github.malonetalk.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import io.github.malonetalk.annotation.RequirePermission;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.model.converter.BatchQueryConverter;
import io.github.malonetalk.model.converter.UserConverter;
import io.github.malonetalk.model.dto.AssignRoleDto;
import io.github.malonetalk.model.dto.BatchCreateUserDto;
import io.github.malonetalk.model.dto.BatchUpdateUserStatusDto;
import io.github.malonetalk.model.dto.LocalLoginUpdateDto;
import io.github.malonetalk.model.dto.ResetPasswordDto;
import io.github.malonetalk.model.dto.UserCreateDto;
import io.github.malonetalk.model.dto.UserPageQuery;
import io.github.malonetalk.model.dto.UserUpdateDto;
import io.github.malonetalk.model.holder.UserContextHolder;
import io.github.malonetalk.model.vo.BatchCreatedUserVo;
import io.github.malonetalk.model.vo.BatchQueryVo;
import io.github.malonetalk.model.vo.BooleanVo;
import io.github.malonetalk.model.vo.ListVo;
import io.github.malonetalk.model.vo.ScalarVo;
import io.github.malonetalk.model.vo.UserVo;
import io.github.malonetalk.service.permission.SysUserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.AllArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户管理 CRUD（权限轮次再加 @AdminOnly；本轮登录后即可用）。
 *
 * <p>username 唯一性由 Service 层保证；password 不允许通过 update 接口修改（需调用重置密码）。
 */
@RestController
@AllArgsConstructor
@RequestMapping("/api/sys/user")
@Validated
public class SysUserController {

    private final SysUserService sysUserService;
    private final UserConverter userConverter;
    private final UserContextHolder holder;

    @GetMapping
    @RequirePermission(PermissionEnum.SYS_USER_READ)
    public BatchQueryVo<UserVo> list(@Valid UserPageQuery query) {
        IPage<UserVo> page = sysUserService.page(query).convert(userConverter::toVo);
        return BatchQueryConverter.toVo(page);
    }

    @PostMapping
    @RequirePermission(value = PermissionEnum.SYS_USER_CREATE, secondFactorSensitive = true)
    public UserVo create(@Valid @RequestBody UserCreateDto dto) {
        return userConverter.toVo(sysUserService.create(holder.checkAndGet(), dto));
    }

    /** 批量创建指定角色的本地账号，响应中的初始密码仅返回一次。 */
    @PostMapping("/batch")
    @RequirePermission(value = PermissionEnum.SYS_USER_CREATE, secondFactorSensitive = true)
    public ListVo<BatchCreatedUserVo> batchCreate(@Valid @RequestBody BatchCreateUserDto dto) {
        return new ListVo<>(
                sysUserService.batchCreate(holder.checkAndGet(), dto).stream()
                        .map(userConverter::toBatchCreatedUserVo)
                        .toList());
    }

    @PutMapping("/{id}")
    @RequirePermission(value = PermissionEnum.SYS_USER_UPDATE, secondFactorSensitive = true)
    public UserVo update(@PathVariable Integer id, @Valid @RequestBody UserUpdateDto dto) {
        return userConverter.toVo(sysUserService.update(holder.checkAndGet(), id, dto));
    }

    /** 管理员重置用户密码（不需旧密码）。 */
    @PutMapping("/{id}/password")
    @RequirePermission(value = PermissionEnum.SYS_USER_RESET_PASSWORD, secondFactorSensitive = true)
    public BooleanVo resetPassword(
            @PathVariable Integer id, @Valid @RequestBody ResetPasswordDto dto) {
        sysUserService.resetPassword(holder.checkAndGet(), id, dto.newPassword());
        return BooleanVo.TRUE;
    }

    /** 启 / 停用户。 */
    @PutMapping("/{id}/status")
    @RequirePermission(value = PermissionEnum.SYS_USER_SET_STATUS, secondFactorSensitive = true)
    public BooleanVo updateStatus(
            @PathVariable Integer id, @RequestParam @Min(0) @Max(1) Integer status) {
        sysUserService.updateStatus(holder.checkAndGet(), id, status);
        return BooleanVo.TRUE;
    }

    /** 管理员启停用户的本地密码登录，用于第三方平台不可用时恢复登录、或关闭指定账号的密码入口。 */
    @PutMapping("/{id}/local-login")
    @RequirePermission(value = PermissionEnum.SYS_USER_UPDATE, secondFactorSensitive = true)
    public UserVo updateLocalLogin(
            @PathVariable Integer id, @Valid @RequestBody LocalLoginUpdateDto dto) {
        return userConverter.toVo(
                sysUserService.updateLocalLoginEnabled(
                        holder.checkAndGet(), id, Boolean.TRUE.equals(dto.enabled())));
    }

    /** 批量启用或禁用用户，已达到目标状态的用户会被忽略，返回实际更新数量。 */
    @PutMapping("/batch-status")
    @RequirePermission(value = PermissionEnum.SYS_USER_SET_STATUS, secondFactorSensitive = true)
    public ScalarVo<Integer> batchUpdateStatus(@Valid @RequestBody BatchUpdateUserStatusDto dto) {
        return new ScalarVo<>(
                sysUserService.batchUpdateStatus(holder.checkAndGet(), dto.ids(), dto.status()));
    }

    @RequirePermission(value = PermissionEnum.SYS_USER_ASSIGN_ROLE, secondFactorSensitive = true)
    @PutMapping("/{id}/role")
    public BooleanVo assignRole(@PathVariable Integer id, @RequestBody @Valid AssignRoleDto dto) {
        sysUserService.assignRole(holder.checkAndGet(), id, dto.roleId());
        return BooleanVo.TRUE;
    }
}
