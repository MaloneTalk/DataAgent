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

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.malonetalk.annotation.RequirePermission;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.mapper.SysRoleMapper;
import io.github.malonetalk.mapper.SysUserMapper;
import io.github.malonetalk.model.bo.SysUserBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.converter.UserConverter;
import io.github.malonetalk.model.dto.BaseBatchQueryDto;
import io.github.malonetalk.model.dto.UserCreateDto;
import io.github.malonetalk.model.dto.UserUpdateDto;
import io.github.malonetalk.model.po.SysUserPo;
import io.github.malonetalk.service.permission.PermissionService;
import io.github.malonetalk.service.permission.SysUserService;
import io.github.malonetalk.utils.PasswordUtils;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@AllArgsConstructor
public class SysUserServiceImpl implements SysUserService {

    private final SysUserMapper sysUserMapper;
    private final SysRoleMapper sysRoleMapper;
    private final UserConverter userConverter;
    private final PermissionService permissions;

    @Override
    public SysUserBo bootstrapInitialAdmin(String initialPassword) {
        if (sysUserMapper.selectCount(null) > 0) {
            return null;
        }
        if (initialPassword == null || initialPassword.isBlank()) {
            throw new IllegalStateException(
                    "No user exists and admin.init-password (env ADMIN_INIT_PASSWORD) is not set. "
                            + "Configure it before first startup to bootstrap the admin account.");
        }
        SysUserPo admin = new SysUserPo();
        admin.setUsername("admin");
        admin.setPasswordHash(PasswordUtils.hash(initialPassword));
        admin.setDisplayName("超级管理员");
        admin.setRoleId(0);
        admin.setSuperAdmin(true);
        admin.setIdpType("LOCAL");
        admin.setIdpUserId(null);
        admin.setStatus(1);
        sysUserMapper.insert(admin);
        return userConverter.toBo(admin);
    }

    @Override
    public SysUserBo findByUsername(String username) {
        return userConverter.toBo(selectLocalByUsername(username));
    }

    @Override
    public IPage<SysUserBo> page(BaseBatchQueryDto dto) {
        long current = dto.getPage() == null ? 1L : dto.getPage();
        long size = dto.getPageSize() == null ? 20L : dto.getPageSize();
        boolean asc = "asc".equalsIgnoreCase(dto.getSortOrder());
        Page<SysUserPo> page =
                sysUserMapper.selectPage(
                        new Page<>(current, size),
                        Wrappers.<SysUserPo>lambdaQuery().orderBy(true, asc, SysUserPo::getId));
        return page.convert(userConverter::toBo);
    }

    @Transactional
    @Override
    public SysUserBo create(UserContextBo actor, UserCreateDto dto) {
        if (selectLocalByUsername(dto.username()) != null) {
            throw BusinessErrorBuilder.forType(ErrorType.DATA_CONFLICT)
                    .message("用户名 '" + dto.username() + "' 已存在")
                    .toException();
        }
        if (dto.roleId() != 0) requireRoleAssignment(actor);
        lockRoleIfAssigned(dto.roleId());
        SysUserPo user = new SysUserPo();
        user.setUsername(dto.username());
        user.setPasswordHash(PasswordUtils.hash(dto.password()));
        user.setDisplayName(dto.displayName());
        user.setRoleId(dto.roleId());
        user.setIdpType("LOCAL");
        user.setStatus(1);
        sysUserMapper.insert(user);
        return userConverter.toBo(user);
    }

    @Override
    public SysUserBo update(UserContextBo actor, Integer id, UserUpdateDto dto) {
        SysUserPo user = requireUser(id);
        protectAdmin(actor, user);
        user.setDisplayName(dto.displayName());
        SysUserPo patch = new SysUserPo();
        patch.setId(id);
        patch.setDisplayName(dto.displayName());
        sysUserMapper.updateById(patch);
        return userConverter.toBo(user);
    }

    @Transactional
    @Override
    @RequirePermission(value = PermissionEnum.SYS_USER_ASSIGN_ROLE, userId = "#actor.userId()")
    public void assignRole(UserContextBo actor, Integer id, Integer roleId) {
        lockRoleIfAssigned(roleId);
        SysUserPo user = requireUser(id);
        protectAdmin(actor, user);
        Integer previous = user.getRoleId();
        SysUserPo patch = new SysUserPo();
        patch.setId(id);
        patch.setRoleId(roleId);
        sysUserMapper.updateById(patch);
        log.info(
                "Role assignment: actor={}, user={}, before={}, after={}",
                actor.userId(),
                id,
                previous,
                roleId);
    }

    @Override
    public void changePassword(Integer userId, String oldPassword, String newPassword) {
        SysUserPo user = requireUser(userId);
        if (user.getPasswordHash() == null
                || !PasswordUtils.verify(oldPassword, user.getPasswordHash())) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("旧密码不正确")
                    .toException();
        }
        updatePassword(userId, newPassword);
    }

    @Override
    public void resetPassword(UserContextBo actor, Integer id, String newPassword) {
        SysUserPo user = requireUser(id);
        protectAdmin(actor, user);
        if (user.getPasswordHash() == null) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("外部身份源用户无法重置密码")
                    .toException();
        }
        updatePassword(id, newPassword);
    }

    @Override
    public void updateStatus(UserContextBo actor, Integer id, Integer status) {
        protectAdmin(actor, requireUser(id));
        SysUserPo patch = new SysUserPo();
        patch.setId(id);
        patch.setStatus(status);
        sysUserMapper.updateById(patch);
    }

    private void updatePassword(Integer id, String newPassword) {
        SysUserPo patch = new SysUserPo();
        patch.setId(id);
        patch.setPasswordHash(PasswordUtils.hash(newPassword));
        sysUserMapper.updateById(patch);
    }

    private SysUserPo selectLocalByUsername(String username) {
        return sysUserMapper.selectOne(
                Wrappers.<SysUserPo>lambdaQuery()
                        .eq(SysUserPo::getUsername, username)
                        .eq(SysUserPo::getIdpType, "LOCAL"));
    }

    private SysUserPo requireUser(Integer id) {
        SysUserPo user = sysUserMapper.selectById(id);
        if (user == null) {
            throw BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                    .message("用户不存在")
                    .toException();
        }
        return user;
    }

    private void lockRoleIfAssigned(Integer roleId) {
        if (roleId == 0) return; // 0 = 未分配角色
        if (sysRoleMapper.lockById(roleId) == null) {
            throw BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                    .message("角色ID " + roleId + " 不存在")
                    .toException();
        }
    }

    private void requireRoleAssignment(UserContextBo actor) {
        permissions.require(actor, PermissionEnum.SYS_USER_ASSIGN_ROLE);
    }

    private void protectAdmin(UserContextBo actor, SysUserPo target) {
        if (Boolean.TRUE.equals(target.getSuperAdmin())
                && !Boolean.TRUE.equals(actor.superAdmin())) {
            throw BusinessErrorBuilder.forType(ErrorType.FORBIDDEN).toException();
        }
    }
}
