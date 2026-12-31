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
import io.github.malonetalk.mapper.SysUserIdentityMapper;
import io.github.malonetalk.mapper.SysUserMapper;
import io.github.malonetalk.model.bo.UserIdentityBo;
import io.github.malonetalk.model.converter.ThirdPartyIdentityConverter;
import io.github.malonetalk.model.po.SysUserIdentityPo;
import io.github.malonetalk.model.po.SysUserPo;
import io.github.malonetalk.service.permission.ThirdPartyAuthProviderService;
import io.github.malonetalk.service.permission.ThirdPartyIdentityService;
import io.github.malonetalk.spi.identity.ThirdPartyIdentityBo;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@AllArgsConstructor
public class ThirdPartyIdentityServiceImpl implements ThirdPartyIdentityService {

    private static final int MAX_DISPLAY_NAME_LENGTH = 128;

    private final SysUserIdentityMapper identityMapper;
    private final SysUserMapper sysUserMapper;
    private final ThirdPartyAuthProviderService providerService;
    private final ThirdPartyIdentityConverter converter;

    @Override
    public Optional<Integer> findBoundUserId(String provider, String externalUserId) {
        if (!hasText(provider) || !hasText(externalUserId)) {
            return Optional.empty();
        }
        SysUserIdentityPo binding =
                identityMapper.selectByExternalIdentity(
                        normalizeProvider(provider), externalUserId.strip());
        return binding == null ? Optional.empty() : Optional.of(binding.getUserId());
    }

    @Override
    public List<UserIdentityBo> listByUser(Integer userId) {
        return identityMapper.selectByUserId(userId).stream()
                .map(po -> converter.toBo(po, providerService.resolveDisplayName(po.getProvider())))
                .toList();
    }

    @Override
    public boolean hasEnabledBinding(Integer userId) {
        if (userId == null) {
            return false;
        }
        Set<String> enabledProviders = providerService.enabledProviderCodes();
        return identityMapper.selectByUserId(userId).stream()
                .anyMatch(identity -> enabledProviders.contains(identity.getProvider()));
    }

    @Transactional
    @Override
    public void bind(Integer userId, String provider, ThirdPartyIdentityBo identity) {
        if (userId == null) {
            throw BusinessErrorBuilder.forType(ErrorType.THIRD_PARTY_AUTH_STATE_INVALID)
                    .toException();
        }
        if (identity == null || !hasText(identity.externalUserId())) {
            throw BusinessErrorBuilder.forType(ErrorType.THIRD_PARTY_AUTH_FAILED)
                    .message("第三方身份缺少用户标识。")
                    .toException();
        }
        String normalizedProvider = normalizeProvider(provider);
        // 锁住平台配置行，串行化同一平台下的绑定检查与写入，弥补逻辑删除场景下未建唯一约束。
        providerService.lockEnabledConfig(normalizedProvider);
        String externalUserId = identity.externalUserId().strip();
        SysUserIdentityPo existingExternal =
                identityMapper.selectByExternalIdentity(normalizedProvider, externalUserId);
        if (existingExternal != null) {
            if (!userId.equals(existingExternal.getUserId())) {
                throw BusinessErrorBuilder.forType(ErrorType.THIRD_PARTY_IDENTITY_ALREADY_BOUND)
                        .toException();
            }
            updateSnapshot(existingExternal.getId(), identity);
            return;
        }
        SysUserIdentityPo existingUserProvider =
                identityMapper.selectByUserAndProvider(userId, normalizedProvider);
        if (existingUserProvider != null) {
            throw BusinessErrorBuilder.forType(ErrorType.THIRD_PARTY_PROVIDER_ALREADY_BOUND)
                    .toException();
        }
        SysUserIdentityPo binding = new SysUserIdentityPo();
        binding.setUserId(userId);
        binding.setProvider(normalizedProvider);
        binding.setExternalUserId(externalUserId);
        binding.setExternalDisplayName(truncate(identity.displayName()));
        identityMapper.insert(binding);
    }

    @Transactional
    @Override
    public void unbind(Integer userId, String provider) {
        if (userId == null || !hasText(provider)) {
            return;
        }
        String normalizedProvider = normalizeProvider(provider);
        providerService.lockProvider(normalizedProvider);
        SysUserIdentityPo existing =
                identityMapper.selectByUserAndProvider(userId, normalizedProvider);
        if (existing == null) {
            return;
        }
        SysUserPo user = sysUserMapper.selectById(userId);
        if (user != null && Boolean.FALSE.equals(user.getLocalLoginEnabled())) {
            Set<String> enabledProviders = providerService.enabledProviderCodes();
            boolean hasOtherEnabledBinding =
                    identityMapper.selectByUserId(userId).stream()
                            .anyMatch(
                                    identity ->
                                            !normalizedProvider.equals(identity.getProvider())
                                                    && enabledProviders.contains(
                                                            identity.getProvider()));
            if (!hasOtherEnabledBinding) {
                throw BusinessErrorBuilder.forType(ErrorType.LOCAL_LOGIN_LAST_METHOD_REQUIRED)
                        .message("本地登录已禁用，解绑后至少需要保留一种可用的第三方登录方式")
                        .toException();
            }
        }
        identityMapper.delete(
                Wrappers.<SysUserIdentityPo>lambdaQuery()
                        .eq(SysUserIdentityPo::getUserId, userId)
                        .eq(SysUserIdentityPo::getProvider, normalizedProvider));
    }

    private void updateSnapshot(Integer id, ThirdPartyIdentityBo identity) {
        SysUserIdentityPo patch = new SysUserIdentityPo();
        patch.setId(id);
        patch.setExternalDisplayName(truncate(identity.displayName()));
        identityMapper.updateById(patch);
    }

    private String truncate(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.strip();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed.length() > MAX_DISPLAY_NAME_LENGTH
                ? trimmed.substring(0, MAX_DISPLAY_NAME_LENGTH)
                : trimmed;
    }

    private String normalizeProvider(String provider) {
        return provider == null ? "" : provider.strip().toLowerCase(Locale.ROOT);
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
