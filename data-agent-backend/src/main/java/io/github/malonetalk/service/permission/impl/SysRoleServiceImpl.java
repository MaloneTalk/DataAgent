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

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.github.malonetalk.annotation.OperationLog;
import io.github.malonetalk.annotation.RequirePermission;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.mapper.SysInviteCodeMapper;
import io.github.malonetalk.mapper.SysRoleMapper;
import io.github.malonetalk.mapper.SysUserMapper;
import io.github.malonetalk.model.bo.RoleBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.converter.RoleConverter;
import io.github.malonetalk.model.dto.RoleRequest;
import io.github.malonetalk.model.po.SysInviteCodePo;
import io.github.malonetalk.model.po.SysRolePo;
import io.github.malonetalk.model.po.SysUserPo;
import io.github.malonetalk.service.permission.RolePermissionService;
import io.github.malonetalk.service.permission.SysRoleService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@AllArgsConstructor
public class SysRoleServiceImpl implements SysRoleService {

    private final SysRoleMapper sysRoleMapper;
    private final SysUserMapper userMapper;
    private final SysInviteCodeMapper inviteCodeMapper;
    private final RoleConverter roleConverter;
    private final RolePermissionService permissions;

    @Override
    public List<RoleBo> listAll() {
        return sysRoleMapper.selectAll().stream().map(roleConverter::toResponse).toList();
    }

    @Override
    public Optional<String> findName(Integer roleId) {
        if (roleId == null || roleId <= 0) {
            return Optional.empty();
        }
        return Optional.ofNullable(sysRoleMapper.selectById(roleId)).map(SysRolePo::getName);
    }

    @Override
    public RoleBo create(RoleRequest request) {
        checkNameConflict(request.name(), null);
        SysRolePo role = roleConverter.toPo(request, LocalDateTime.now());
        sysRoleMapper.insert(role);
        return roleConverter.toResponse(role);
    }

    @Transactional
    @Override
    @RequirePermission(
            value = {PermissionEnum.SYS_ROLE_CREATE, PermissionEnum.SYS_ROLE_GRANT},
            userId = "#actor.userId()")
    @OperationLog(value = "role.copy", userId = "#actor.userId()", resourceId = "#result.id()")
    public RoleBo copy(UserContextBo actor, Integer sourceRoleId, RoleRequest request) {
        // 先锁源角色再做普通查询，避免可重复读在等待授权更新提交前就建立旧快照。
        if (sysRoleMapper.lockById(sourceRoleId) == null) {
            throw BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                    .message("角色不存在")
                    .toException();
        }
        checkNameConflict(request.name(), null);
        SysRolePo source = sysRoleMapper.selectById(sourceRoleId);
        SysRolePo role = roleConverter.toPo(request, LocalDateTime.now());
        if (request.forceSecondFactor() == null && source != null) {
            role.setForceSecondFactor(source.getForceSecondFactor());
        }
        sysRoleMapper.insert(role);
        permissions.copyGrants(actor, sourceRoleId, role.getId());
        return roleConverter.toResponse(role);
    }

    @Override
    public RoleBo update(Integer id, RoleRequest request) {
        SysRolePo role = requireRole(id);
        checkNameConflict(request.name(), id);
        role.setName(request.name());
        role.setDescription(request.description());
        if (request.forceSecondFactor() != null) {
            role.setForceSecondFactor(request.forceSecondFactor());
        }
        sysRoleMapper.updateById(role);
        return roleConverter.toResponse(role);
    }

    @Override
    public long countActiveInviteCodes(Integer id) {
        requireRole(id);
        Long count =
                inviteCodeMapper.selectCount(
                        Wrappers.<SysInviteCodePo>lambdaQuery()
                                .eq(SysInviteCodePo::getRoleId, id)
                                .eq(SysInviteCodePo::getStatus, 1));
        return count == null ? 0L : count;
    }

    @Transactional
    @Override
    public void delete(Integer id, boolean disableInviteCodes) {
        if (sysRoleMapper.lockById(id) == null) {
            throw BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                    .message("角色不存在")
                    .toException();
        }
        if (userMapper.selectCount(Wrappers.<SysUserPo>lambdaQuery().eq(SysUserPo::getRoleId, id))
                > 0) {
            throw BusinessErrorBuilder.forType(ErrorType.ROLE_REFERENCED_BY_USERS)
                    .message("角色仍被用户使用")
                    .toException();
        }
        long activeInvites =
                inviteCodeMapper.selectCount(
                        Wrappers.<SysInviteCodePo>lambdaQuery()
                                .eq(SysInviteCodePo::getRoleId, id)
                                .eq(SysInviteCodePo::getStatus, 1));
        if (activeInvites > 0 && !disableInviteCodes) {
            throw BusinessErrorBuilder.forType(ErrorType.ROLE_HAS_ACTIVE_INVITE_CODES)
                    .message("角色仍有 " + activeInvites + " 个启用中的邀请码，请确认是否一并禁用")
                    .toException();
        }
        if (activeInvites > 0) {
            inviteCodeMapper.update(
                    Wrappers.<SysInviteCodePo>lambdaUpdate()
                            .eq(SysInviteCodePo::getRoleId, id)
                            .eq(SysInviteCodePo::getStatus, 1)
                            .set(SysInviteCodePo::getStatus, 0));
        }
        permissions.deleteByRoleId(id);
        sysRoleMapper.deleteById(id);
    }

    private void checkNameConflict(String name, Integer excludeId) {
        List<SysRolePo> all = sysRoleMapper.selectAll();
        for (SysRolePo role : all) {
            if (role.getName().equals(name) && !role.getId().equals(excludeId)) {
                throw BusinessErrorBuilder.forType(ErrorType.ROLE_NAME_ALREADY_EXISTS)
                        .message("角色名 '" + name + "' 已存在")
                        .toException();
            }
        }
    }

    private SysRolePo requireRole(Integer id) {
        SysRolePo role = sysRoleMapper.selectById(id);
        if (role == null) {
            throw BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                    .message("角色不存在")
                    .toException();
        }
        return role;
    }
}
