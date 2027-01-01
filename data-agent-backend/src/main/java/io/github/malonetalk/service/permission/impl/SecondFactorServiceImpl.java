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
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.mapper.SysRoleMapper;
import io.github.malonetalk.mapper.SysUserMapper;
import io.github.malonetalk.mapper.SysUserPasskeyMapper;
import io.github.malonetalk.mapper.SysUserRecoveryCodeMapper;
import io.github.malonetalk.model.bo.PasskeyCredentialBo;
import io.github.malonetalk.model.bo.SecondFactorStatusBo;
import io.github.malonetalk.model.bo.StepUpBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.po.SysRolePo;
import io.github.malonetalk.model.po.SysUserPasskeyPo;
import io.github.malonetalk.model.po.SysUserPo;
import io.github.malonetalk.model.po.SysUserRecoveryCodePo;
import io.github.malonetalk.properties.SecondFactorProperties;
import io.github.malonetalk.service.permission.SecondFactorService;
import io.github.malonetalk.service.permission.SysUserService;
import io.github.malonetalk.utils.JwtUtils;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SecondFactorServiceImpl implements SecondFactorService {

    private final SysUserMapper sysUserMapper;
    private final SysRoleMapper sysRoleMapper;
    private final SysUserPasskeyMapper passkeyMapper;
    private final SysUserRecoveryCodeMapper recoveryCodeMapper;
    private final SysUserService sysUserService;
    private final JwtUtils jwtUtils;
    private final SecondFactorProperties properties;

    @Override
    public void requireEnabled() {
        if (!properties.isEnabled()) {
            throw BusinessErrorBuilder.forType(ErrorType.SECOND_FACTOR_DISABLED).toException();
        }
    }

    @Override
    public SecondFactorStatusBo status(Integer userId) {
        SysUserPo user = requireActiveState(userId);
        boolean enabled = properties.isEnabled();
        List<SysUserPasskeyPo> passkeys =
                passkeyMapper.selectList(
                        Wrappers.<SysUserPasskeyPo>lambdaQuery()
                                .eq(SysUserPasskeyPo::getUserId, userId)
                                .orderByAsc(SysUserPasskeyPo::getCreateTime));
        int recoveryCount =
                Math.toIntExact(
                        recoveryCodeMapper.selectCount(
                                Wrappers.<SysUserRecoveryCodePo>lambdaQuery()
                                        .eq(SysUserRecoveryCodePo::getUserId, userId)
                                        .isNull(SysUserRecoveryCodePo::getUsedAt)));
        boolean totpEnabled = Boolean.TRUE.equals(user.getTotpEnabled());
        boolean passkeyEnabled = properties.getPasskey().isEnabled();
        boolean hasFactor = totpEnabled || (passkeyEnabled && !passkeys.isEmpty());
        boolean superAdminForced = isSuperAdminForced(user);
        boolean roleOnlyForced = isRoleForced(user);
        boolean roleForced = superAdminForced || roleOnlyForced;
        String roleName = roleOnlyForced ? roleName(user) : null;
        boolean userEnabled = Boolean.TRUE.equals(user.getRequireSecondFactor());
        boolean effectiveRequired = enabled && (roleForced || userEnabled);
        String forcedBy =
                !enabled
                        ? "NONE"
                        : superAdminForced
                                ? "SUPER_ADMIN"
                                : roleOnlyForced ? "ROLE" : userEnabled ? "USER" : "NONE";
        return SecondFactorStatusBo.builder()
                .enabled(enabled)
                .roleForced(roleForced)
                .superAdminForced(superAdminForced)
                .forcedBy(forcedBy)
                .roleName(roleName)
                .userEnabled(userEnabled)
                .effectiveRequired(effectiveRequired)
                .setupRequired(effectiveRequired && !hasFactor)
                .totpEnabled(totpEnabled)
                .passkeyEnabled(passkeyEnabled)
                .passkeys(
                        passkeys.stream()
                                .map(
                                        item ->
                                                PasskeyCredentialBo.builder()
                                                        .id(item.getId())
                                                        .name(item.getName())
                                                        .createTime(item.getCreateTime())
                                                        .lastUsedAt(item.getLastUsedAt())
                                                        .build())
                                .toList())
                .recoveryCodeCount(hasFactor ? recoveryCount : 0)
                .build();
    }

    @Override
    public void requireSatisfied(UserContextBo user, String rawStepUpToken) {
        if (!properties.isEnabled()) {
            return;
        }
        SysUserPo state = requireActiveState(user.userId());
        boolean roleForced = roleForced(state);
        boolean userEnabled = Boolean.TRUE.equals(state.getRequireSecondFactor());
        if (!roleForced && !userEnabled) {
            return;
        }
        boolean hasFactor = hasBoundFactor(state);
        if (!hasFactor) {
            throw BusinessErrorBuilder.forType(ErrorType.SECOND_FACTOR_SETUP_REQUIRED)
                    .toException();
        }
        requireTokenMatches(state, rawStepUpToken, false);
    }

    @Override
    public void requireValidStepUp(Integer userId, String rawStepUpToken) {
        requireTokenMatches(requireActiveState(userId), rawStepUpToken, false);
    }

    @Override
    public String requireManagementProof(
            Integer userId, String password, String rawStepUpToken, boolean allowRecovery) {
        SysUserPo state = requireActiveState(userId);
        if (hasBoundFactor(state)) {
            return requireTokenMatches(state, rawStepUpToken, allowRecovery);
        }
        sysUserService.verifyCurrentPassword(userId, password);
        return "password";
    }

    @Override
    public StepUpBo issueStepUp(Integer userId, String method) {
        requireEnabled();
        SysUserPo state = requireActiveState(userId);
        int tokenVersion = state.getTokenVersion() == null ? 0 : state.getTokenVersion();
        String token = jwtUtils.generateStepUp(state.getId(), tokenVersion, method);
        LocalDateTime expiresAt = LocalDateTime.now().plus(properties.getStepUpTtl());
        return new StepUpBo(token, expiresAt);
    }

    @Transactional
    @Override
    public SecondFactorStatusBo updatePreference(
            Integer userId, boolean enabled, String password, String rawStepUpToken) {
        requireEnabled();
        SysUserPo state = requireActiveState(userId);
        if (roleForced(state)) {
            throw BusinessErrorBuilder.forType(ErrorType.SECOND_FACTOR_REQUIRED_BY_ROLE)
                    .toException();
        }
        requireManagementProof(userId, password, rawStepUpToken, false);
        SysUserPo patch = new SysUserPo();
        patch.setId(userId);
        patch.setRequireSecondFactor(enabled);
        sysUserMapper.updateById(patch);
        return status(userId);
    }

    @Override
    public boolean hasBoundFactor(Integer userId) {
        return hasBoundFactor(requireActiveState(userId));
    }

    private SysUserPo requireActiveState(Integer userId) {
        SysUserPo state = userId == null ? null : sysUserMapper.selectSecondFactorState(userId);
        if (state == null || !Integer.valueOf(1).equals(state.getStatus())) {
            throw BusinessErrorBuilder.forType(ErrorType.UNAUTHORIZED).toException();
        }
        return state;
    }

    private boolean hasBoundFactor(SysUserPo state) {
        if (Boolean.TRUE.equals(state.getTotpEnabled())) {
            return true;
        }
        if (!properties.getPasskey().isEnabled()) {
            return false;
        }
        return passkeyMapper.selectCount(
                        Wrappers.<SysUserPasskeyPo>lambdaQuery()
                                .eq(SysUserPasskeyPo::getUserId, state.getId()))
                > 0;
    }

    private boolean roleForced(SysUserPo user) {
        return isSuperAdminForced(user) || isRoleForced(user);
    }

    private boolean isSuperAdminForced(SysUserPo user) {
        return Boolean.TRUE.equals(user.getSuperAdmin()) && properties.isForceSuperAdmin();
    }

    private boolean isRoleForced(SysUserPo user) {
        if (Boolean.TRUE.equals(user.getSuperAdmin())) {
            return false;
        }
        if (user.getRoleId() == null || user.getRoleId() <= 0) {
            return false;
        }
        SysRolePo role = sysRoleMapper.selectById(user.getRoleId());
        return role != null && Boolean.TRUE.equals(role.getForceSecondFactor());
    }

    private String roleName(SysUserPo user) {
        if (user.getRoleId() == null || user.getRoleId() <= 0) {
            return null;
        }
        SysRolePo role = sysRoleMapper.selectById(user.getRoleId());
        return role == null ? null : role.getName();
    }

    private String requireTokenMatches(
            SysUserPo state, String rawStepUpToken, boolean allowRecovery) {
        JwtUtils.StepUpClaims claims = jwtUtils.parseStepUp(rawStepUpToken);
        int currentVersion = state.getTokenVersion() == null ? 0 : state.getTokenVersion();
        if (claims == null
                || !state.getId().equals(claims.userId())
                || claims.tokenVersion() != currentVersion) {
            throw BusinessErrorBuilder.forType(ErrorType.SECOND_FACTOR_REQUIRED).toException();
        }
        if (!allowRecovery && METHOD_RECOVERY_CODE.equals(claims.method())) {
            throw BusinessErrorBuilder.forType(ErrorType.SECOND_FACTOR_REQUIRED)
                    .message("Recovery codes can only be used to manage two-factor methods.")
                    .toException();
        }
        return claims.method();
    }
}
