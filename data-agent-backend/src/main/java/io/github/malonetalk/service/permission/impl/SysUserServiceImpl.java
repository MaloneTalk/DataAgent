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

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.malonetalk.annotation.OperationLog;
import io.github.malonetalk.annotation.RequirePermission;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.helper.permission.BatchAccountHelper;
import io.github.malonetalk.mapper.SysRoleMapper;
import io.github.malonetalk.mapper.SysUserMapper;
import io.github.malonetalk.model.bo.BatchCreateUserBo;
import io.github.malonetalk.model.bo.BatchCreatedUserBo;
import io.github.malonetalk.model.bo.SysUserBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.converter.BatchUserConverter;
import io.github.malonetalk.model.converter.UserConverter;
import io.github.malonetalk.model.dto.BatchCreateUserDto;
import io.github.malonetalk.model.dto.UserCreateDto;
import io.github.malonetalk.model.dto.UserPageQuery;
import io.github.malonetalk.model.dto.UserUpdateDto;
import io.github.malonetalk.model.po.SysUserPo;
import io.github.malonetalk.service.permission.PermissionService;
import io.github.malonetalk.service.permission.SysUserService;
import io.github.malonetalk.service.permission.ThirdPartyIdentityService;
import io.github.malonetalk.spi.lock.KeyedLock;
import io.github.malonetalk.utils.PageQueryUtils;
import io.github.malonetalk.utils.PasswordUtils;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@AllArgsConstructor
@Slf4j
public class SysUserServiceImpl implements SysUserService {

    private final SysUserMapper sysUserMapper;
    private final SysRoleMapper sysRoleMapper;
    private final UserConverter userConverter;
    private final BatchUserConverter batchUserConverter;
    private final PermissionService permissions;
    private final ThirdPartyIdentityService identityService;
    private final KeyedLock keyedLock;
    private final TransactionTemplate transactionTemplate;

    @Override
    public boolean initialized() {
        return sysUserMapper.selectCount(null) > 0;
    }

    /** 仅在没有任何用户时创建第一个超级管理员；调用方的互斥锁必须覆盖本事务方法返回前的提交过程。 */
    @Transactional
    @Override
    public SysUserBo createInitialSuperAdmin(String username, String password, String displayName) {
        if (initialized()) {
            throw BusinessErrorBuilder.forType(ErrorType.SYSTEM_ALREADY_INITIALIZED)
                    .message("系统已完成初始化")
                    .toException();
        }
        ensureLocalUsernameAvailable(username);
        SysUserPo admin = localUser(username, password, displayName, 0, false);
        admin.setSuperAdmin(true);
        sysUserMapper.insert(admin);
        return userConverter.toBo(admin);
    }

    @Override
    public SysUserBo findByUsername(String username) {
        return userConverter.toBo(selectLocalByUsername(username));
    }

    @Override
    public SysUserBo findById(Integer userId) {
        return userConverter.toBo(sysUserMapper.selectById(userId));
    }

    @Override
    public IPage<SysUserBo> page(UserPageQuery query) {
        int current = PageQueryUtils.resolvePage(query.page());
        int size = PageQueryUtils.resolvePageSize(query.pageSize());
        boolean asc = "asc".equalsIgnoreCase(query.sortOrder());
        Page<SysUserPo> page =
                sysUserMapper.selectPage(
                        new Page<>(current, size),
                        Wrappers.<SysUserPo>lambdaQuery()
                                .eq(query.status() != null, SysUserPo::getStatus, query.status())
                                .orderBy(true, asc, SysUserPo::getId));
        return page.convert(userConverter::toBo);
    }

    @Transactional
    @Override
    public SysUserBo create(UserContextBo actor, UserCreateDto dto) {
        ensureLocalUsernameAvailable(dto.username());
        if (dto.roleId() != 0) requireRoleAssignment(actor);
        lockRoleIfAssigned(dto.roleId());
        SysUserPo user =
                localUser(dto.username(), dto.password(), dto.displayName(), dto.roleId(), true);
        sysUserMapper.insert(user);
        return userConverter.toBo(user);
    }

    @Transactional
    @Override
    @RequirePermission(value = PermissionEnum.SYS_USER_CREATE, userId = "#actor.userId()")
    @OperationLog(value = "user.batch.create", userId = "#actor.userId()", roleId = "#dto.roleId()")
    public List<BatchCreatedUserBo> batchCreate(UserContextBo actor, BatchCreateUserDto dto) {
        BatchCreateUserBo request = batchUserConverter.toBo(dto);
        if (request.roleId() != 0) requireRoleAssignment(actor);
        lockRoleIfAssigned(request.roleId());
        List<BatchCreatedUserBo> plans = BatchAccountHelper.resolve(request);
        ensureLocalUsernamesAvailable(plans.stream().map(BatchCreatedUserBo::username).toList());
        List<SysUserPo> users =
                plans.stream()
                        .map(
                                plan ->
                                        localUser(
                                                plan.username(),
                                                plan.initialPassword(),
                                                plan.displayName(),
                                                request.roleId(),
                                                true))
                        .toList();
        sysUserMapper.insert(users);
        return plans;
    }

    @Transactional
    @Override
    public SysUserBo createRegisteredUser(
            Integer roleId, String username, String password, String displayName) {
        if (roleId == null || roleId <= 0) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("注册角色无效")
                    .toException();
        }
        lockRoleIfAssigned(roleId);
        ensureLocalUsernameAvailable(username);
        SysUserPo user = localUser(username, password, displayName, roleId, false);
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

    /** 校验角色和目标用户的管理权限后，替换用户当前关联的角色。 */
    @Transactional
    @Override
    @RequirePermission(value = PermissionEnum.SYS_USER_ASSIGN_ROLE, userId = "#actor.userId()")
    @OperationLog(
            value = "user.role.assign",
            userId = "#actor.userId()",
            resourceId = "#id",
            roleId = "#roleId")
    public void assignRole(UserContextBo actor, Integer id, Integer roleId) {
        lockRoleIfAssigned(roleId);
        SysUserPo user = requireUser(id);
        protectAdmin(actor, user);
        SysUserPo patch = new SysUserPo();
        patch.setId(id);
        patch.setRoleId(roleId);
        sysUserMapper.updateById(patch);
    }

    @Override
    public void changePassword(Integer userId, String oldPassword, String newPassword) {
        SysUserPo user = requireUser(userId);
        if (user.getPasswordHash() == null
                || !PasswordUtils.verify(oldPassword, user.getPasswordHash())) {
            throw BusinessErrorBuilder.forType(ErrorType.INVALID_OLD_PASSWORD)
                    .message("旧密码不正确")
                    .toException();
        }
        updatePassword(user, newPassword, false);
    }

    @Override
    public void resetPassword(UserContextBo actor, Integer id, String newPassword) {
        SysUserPo user = requireUser(id);
        protectAdmin(actor, user);
        if (user.getPasswordHash() == null) {
            throw BusinessErrorBuilder.forType(ErrorType.PASSWORD_RESET_UNSUPPORTED)
                    .message("账号缺少本地密码哈希，无法重置密码")
                    .toException();
        }
        updatePassword(user, newPassword, true);
    }

    @Override
    public void updateStatus(UserContextBo actor, Integer id, Integer status) {
        protectAdmin(actor, requireUser(id));
        SysUserPo patch = new SysUserPo();
        patch.setId(id);
        patch.setStatus(status);
        sysUserMapper.updateById(patch);
    }

    @RequirePermission(value = PermissionEnum.SYS_USER_UPDATE, userId = "#actor.userId()")
    @OperationLog(value = "user.local-login.update", userId = "#actor.userId()", resourceId = "#id")
    @Override
    public SysUserBo updateLocalLoginEnabled(UserContextBo actor, Integer id, boolean enabled) {
        SysUserBo result =
                keyedLock.withLock(
                        AuthMethodLockKeys.LOGIN_METHOD,
                        () ->
                                transactionTemplate.execute(
                                        tx -> {
                                            SysUserPo user = requireUser(id);
                                            protectAdmin(actor, user);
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
                                            user.setLocalLoginEnabled(enabled);
                                            return userConverter.toBo(user);
                                        }));
        log.info(
                "User local login setting updated: userId={}, targetUserId={}, enabled={}",
                actor.userId(),
                id,
                enabled);
        return result;
    }

    @Transactional
    @Override
    @RequirePermission(value = PermissionEnum.SYS_USER_SET_STATUS, userId = "#actor.userId()")
    @OperationLog(value = "user.status.batch.update", userId = "#actor.userId()")
    public int batchUpdateStatus(UserContextBo actor, List<Integer> ids, Integer status) {
        if (ids == null || ids.isEmpty()) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("ids 不能为空")
                    .toException();
        }
        if (status == null || (status != 0 && status != 1)) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("status 只能为 0 或 1")
                    .toException();
        }
        List<Integer> distinctIds = ids.stream().distinct().toList();
        if (distinctIds.size() > 100) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("一次最多处理 100 个用户")
                    .toException();
        }
        List<SysUserPo> targets = sysUserMapper.selectByIds(distinctIds);
        if (targets.size() != distinctIds.size()) {
            throw BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                    .message("用户不存在")
                    .toException();
        }
        targets.forEach(target -> protectAdmin(actor, target));
        List<Integer> toUpdate =
                targets.stream()
                        .filter(user -> !Integer.valueOf(status).equals(user.getStatus()))
                        .map(SysUserPo::getId)
                        .toList();
        if (toUpdate.isEmpty()) {
            return 0;
        }
        return sysUserMapper.update(
                Wrappers.<SysUserPo>lambdaUpdate()
                        .in(SysUserPo::getId, toUpdate)
                        .set(SysUserPo::getStatus, status));
    }

    /** 更新密码并递增 JWT 会话版本，使改密或重置前的所有登录 token 立即失效。 */
    /** 校验当前密码哈希；本地登录开关只影响登录入口，不影响已登录用户的敏感操作确认。 */
    @Override
    public void verifyCurrentPassword(Integer userId, String password) {
        SysUserPo user = userId == null ? null : sysUserMapper.selectById(userId);
        if (user == null
                || user.getPasswordHash() == null
                || password == null
                || !PasswordUtils.verify(password, user.getPasswordHash())) {
            throw BusinessErrorBuilder.forType(ErrorType.INVALID_OLD_PASSWORD).toException();
        }
    }

    private void updatePassword(SysUserPo user, String newPassword, boolean mustChangePassword) {
        int currentVersion = user.getTokenVersion() == null ? 0 : user.getTokenVersion();
        SysUserPo patch = new SysUserPo();
        patch.setId(user.getId());
        patch.setPasswordHash(PasswordUtils.hash(newPassword));
        patch.setMustChangePassword(mustChangePassword);
        patch.setTokenVersion(currentVersion + 1);
        sysUserMapper.updateById(patch);
    }

    private SysUserPo localUser(
            String username,
            String password,
            String displayName,
            Integer roleId,
            boolean mustChangePassword) {
        SysUserPo user = new SysUserPo();
        user.setUsername(username);
        user.setPasswordHash(PasswordUtils.hash(password));
        user.setDisplayName(displayName);
        user.setRoleId(roleId);
        user.setSuperAdmin(false);
        user.setMustChangePassword(mustChangePassword);
        user.setLocalLoginEnabled(true);
        user.setTokenVersion(0);
        user.setStatus(1);
        return user;
    }

    private void ensureLocalUsernameAvailable(String username) {
        if (selectLocalByUsername(username) != null) {
            throw duplicateUsername(username);
        }
    }

    private void ensureLocalUsernamesAvailable(List<String> usernames) {
        if (usernames.isEmpty()) return;
        List<SysUserPo> existing =
                sysUserMapper.selectList(
                        Wrappers.<SysUserPo>lambdaQuery()
                                .select(SysUserPo::getUsername)
                                .in(SysUserPo::getUsername, usernames));
        if (!existing.isEmpty()) {
            throw duplicateUsername(existing.get(0).getUsername());
        }
    }

    private RuntimeException duplicateUsername(String username) {
        return BusinessErrorBuilder.forType(ErrorType.USERNAME_ALREADY_EXISTS)
                .message("用户名 '" + username + "' 已存在")
                .toException();
    }

    private SysUserPo selectLocalByUsername(String username) {
        return sysUserMapper.selectOne(
                Wrappers.<SysUserPo>lambdaQuery().eq(SysUserPo::getUsername, username));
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
