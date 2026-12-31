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

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.malonetalk.annotation.OperationLog;
import io.github.malonetalk.annotation.RequirePermission;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.mapper.SysInviteCodeMapper;
import io.github.malonetalk.mapper.SysRoleMapper;
import io.github.malonetalk.model.bo.InviteCodeBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.converter.InviteCodeConverter;
import io.github.malonetalk.model.dto.InviteCodeCreateDto;
import io.github.malonetalk.model.dto.InviteCodePageQuery;
import io.github.malonetalk.model.po.SysInviteCodePo;
import io.github.malonetalk.model.po.SysRolePo;
import io.github.malonetalk.service.permission.InviteCodeService;
import io.github.malonetalk.service.permission.PermissionService;
import io.github.malonetalk.utils.PageQueryUtils;
import io.github.malonetalk.utils.RandomCodeUtils;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 邀请码管理、启停和注册消费；使用 used_count CAS 保证并发下不超发使用次数。 */
@Service
@AllArgsConstructor
public class InviteCodeServiceImpl implements InviteCodeService {

    private static final int CODE_LENGTH = 16;
    private static final int STATUS_DISABLED = 0;
    private static final int STATUS_ENABLED = 1;

    private final SysInviteCodeMapper inviteCodeMapper;
    private final SysRoleMapper sysRoleMapper;
    private final InviteCodeConverter converter;
    private final PermissionService permissions;

    @Override
    public IPage<InviteCodeBo> page(InviteCodePageQuery query) {
        int page = PageQueryUtils.resolvePage(query.page());
        int size = PageQueryUtils.resolvePageSize(query.pageSize());
        boolean ascending = "asc".equalsIgnoreCase(query.sortOrder());
        LambdaQueryWrapper<SysInviteCodePo> wrapper =
                Wrappers.<SysInviteCodePo>lambdaQuery()
                        .eq(query.roleId() != null, SysInviteCodePo::getRoleId, query.roleId())
                        .eq(query.status() != null, SysInviteCodePo::getStatus, query.status())
                        .orderBy(true, ascending, SysInviteCodePo::getId);
        IPage<SysInviteCodePo> records =
                inviteCodeMapper.selectPage(new Page<>(page, size), wrapper);
        Map<Integer, String> roleNames =
                sysRoleMapper.selectAll().stream()
                        .collect(
                                Collectors.toMap(
                                        SysRolePo::getId,
                                        SysRolePo::getName,
                                        (first, second) -> first));
        return records.convert(po -> converter.toBo(po, roleNames.get(po.getRoleId())));
    }

    @Transactional
    @Override
    @RequirePermission(
            value = {PermissionEnum.SYS_INVITE_MANAGE, PermissionEnum.SYS_USER_ASSIGN_ROLE},
            userId = "#actor.userId()")
    @OperationLog(
            value = "invite.code.create",
            userId = "#actor.userId()",
            resourceId = "#result.id()",
            roleId = "#dto.roleId()")
    public InviteCodeBo create(UserContextBo actor, InviteCodeCreateDto dto) {
        LocalDateTime expireTime = resolveExpireTime(dto.expiryDays());
        if (sysRoleMapper.lockById(dto.roleId()) == null) {
            throw BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                    .message("角色不存在")
                    .toException();
        }
        SysRolePo role = sysRoleMapper.selectById(dto.roleId());
        SysInviteCodePo invite = new SysInviteCodePo();
        invite.setCode(RandomCodeUtils.alphanumeric(CODE_LENGTH));
        invite.setRoleId(dto.roleId());
        invite.setMaxUses(dto.maxUses());
        invite.setUsedCount(0);
        invite.setExpireTime(expireTime);
        invite.setStatus(STATUS_ENABLED);
        inviteCodeMapper.insert(invite);
        return converter.toBo(invite, role == null ? null : role.getName());
    }

    private LocalDateTime resolveExpireTime(Integer expiryDays) {
        if (expiryDays == null || expiryDays < 0 || expiryDays > 3650) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("expiryDays 必须在 0 到 3650 之间")
                    .toException();
        }
        return expiryDays == 0 ? null : LocalDateTime.now().plusDays(expiryDays);
    }

    @Transactional
    @Override
    @RequirePermission(value = PermissionEnum.SYS_INVITE_MANAGE, userId = "#actor.userId()")
    @OperationLog(
            value = "invite.code.status.update",
            userId = "#actor.userId()",
            resourceId = "#id")
    public void updateStatus(UserContextBo actor, Integer id, Integer status) {
        if (status == null || (status != STATUS_DISABLED && status != STATUS_ENABLED)) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("status 只能为 0 或 1")
                    .toException();
        }
        SysInviteCodePo invite = inviteCodeMapper.selectById(id);
        if (invite == null) {
            throw BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                    .message("邀请码不存在")
                    .toException();
        }
        if (status == STATUS_ENABLED) {
            permissions.require(actor, PermissionEnum.SYS_USER_ASSIGN_ROLE);
            if (sysRoleMapper.lockById(invite.getRoleId()) == null) {
                throw BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                        .message("邀请码对应的角色不存在")
                        .toException();
            }
        }
        SysInviteCodePo patch = new SysInviteCodePo();
        patch.setId(id);
        patch.setStatus(status);
        inviteCodeMapper.updateById(patch);
    }

    @Transactional
    @Override
    public InviteCodeBo consumeByCode(String code) {
        if (code == null || code.isBlank()) {
            throw inviteInvalid();
        }
        SysInviteCodePo invite =
                inviteCodeMapper.selectOne(
                        Wrappers.<SysInviteCodePo>lambdaQuery().eq(SysInviteCodePo::getCode, code));
        if (invite == null) {
            throw inviteInvalid();
        }
        LocalDateTime now = LocalDateTime.now();
        int used = invite.getUsedCount() == null ? 0 : invite.getUsedCount();
        boolean expired = invite.getExpireTime() != null && !invite.getExpireTime().isAfter(now);
        boolean exhausted =
                invite.getMaxUses() != null
                        && invite.getMaxUses() > 0
                        && used >= invite.getMaxUses();
        if (!Integer.valueOf(STATUS_ENABLED).equals(invite.getStatus()) || expired || exhausted) {
            throw inviteInvalid();
        }
        // 与角色删除、邀请码创建保持“先锁角色、再写邀请码”的统一顺序。
        if (sysRoleMapper.lockById(invite.getRoleId()) == null) {
            throw inviteInvalid();
        }
        int changed =
                inviteCodeMapper.update(
                        Wrappers.<SysInviteCodePo>lambdaUpdate()
                                .eq(SysInviteCodePo::getId, invite.getId())
                                .eq(SysInviteCodePo::getStatus, STATUS_ENABLED)
                                .eq(SysInviteCodePo::getUsedCount, used)
                                .and(
                                        w ->
                                                w.isNull(SysInviteCodePo::getExpireTime)
                                                        .or()
                                                        .gt(SysInviteCodePo::getExpireTime, now))
                                .and(
                                        w ->
                                                w.eq(SysInviteCodePo::getMaxUses, 0)
                                                        .or()
                                                        .gt(SysInviteCodePo::getMaxUses, used))
                                .set(SysInviteCodePo::getUsedCount, used + 1));
        if (changed != 1) {
            throw BusinessErrorBuilder.forType(ErrorType.INVITE_CODE_USAGE_CONFLICT)
                    .message("邀请码正在被使用，请稍后重试")
                    .toException();
        }
        SysRolePo role = sysRoleMapper.selectById(invite.getRoleId());
        return converter.toBo(invite, role == null ? null : role.getName());
    }

    private RuntimeException inviteInvalid() {
        return BusinessErrorBuilder.forType(ErrorType.INVITE_CODE_INVALID)
                .message("邀请码无效或已过期")
                .toException();
    }
}
