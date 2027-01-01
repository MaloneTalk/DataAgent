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
import dev.samstevens.totp.code.CodeGenerator;
import dev.samstevens.totp.code.DefaultCodeGenerator;
import dev.samstevens.totp.code.HashingAlgorithm;
import dev.samstevens.totp.secret.DefaultSecretGenerator;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.mapper.SysUserMapper;
import io.github.malonetalk.mapper.SysUserPasskeyMapper;
import io.github.malonetalk.model.bo.RecoveryCodesBo;
import io.github.malonetalk.model.bo.SecondFactorStatusBo;
import io.github.malonetalk.model.bo.TotpSetupBo;
import io.github.malonetalk.model.po.SysUserPasskeyPo;
import io.github.malonetalk.model.po.SysUserPo;
import io.github.malonetalk.properties.SecondFactorProperties;
import io.github.malonetalk.service.permission.RecoveryCodeService;
import io.github.malonetalk.service.permission.SecondFactorService;
import io.github.malonetalk.service.permission.TotpService;
import io.github.malonetalk.utils.CredentialEncryptor;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TotpServiceImpl implements TotpService {

    private static final int PERIOD_SECONDS = 30;

    private final SysUserMapper sysUserMapper;
    private final SysUserPasskeyMapper passkeyMapper;
    private final CredentialEncryptor encryptor;
    private final SecondFactorStateSupport support;
    private final RecoveryCodeService recoveryCodes;
    private final SecondFactorService secondFactorService;
    private final SecondFactorProperties properties;
    private final CodeGenerator codeGenerator = new DefaultCodeGenerator(HashingAlgorithm.SHA1, 6);
    private final DefaultSecretGenerator secretGenerator = new DefaultSecretGenerator();

    @Override
    public TotpSetupBo startEnrollment(Integer userId) {
        secondFactorService.requireEnabled();
        SysUserPo state = support.requireActiveState(userId);
        if (Boolean.TRUE.equals(state.getTotpEnabled())) {
            throw BusinessErrorBuilder.forType(ErrorType.SECOND_FACTOR_ALREADY_ENABLED)
                    .toException();
        }
        String secret = secretGenerator.generate();
        SysUserPo patch = new SysUserPo();
        patch.setId(userId);
        patch.setTotpSecret(encryptor.encrypt(secret));
        patch.setTotpEnabled(false);
        patch.setTotpLastUsedStep(null);
        sysUserMapper.updateById(patch);
        return new TotpSetupBo(secret, otpauthUri(state.getUsername(), secret));
    }

    @Override
    public TotpSetupBo currentEnrollment(Integer userId) {
        secondFactorService.requireEnabled();
        SysUserPo state = support.requireActiveState(userId);
        if (!Boolean.TRUE.equals(state.getTotpEnabled())
                || state.getTotpSecret() == null
                || state.getTotpSecret().isBlank()) {
            throw BusinessErrorBuilder.forType(ErrorType.SECOND_FACTOR_SETUP_REQUIRED)
                    .toException();
        }
        String secret = support.decryptSecret(state.getTotpSecret());
        return new TotpSetupBo(secret, otpauthUri(state.getUsername(), secret));
    }

    private String otpauthUri(String username, String secret) {
        String issuer = properties.getTotpIssuer();
        String label = issuer + ":" + username;
        return "otpauth://totp/"
                + URLEncoder.encode(label, StandardCharsets.UTF_8).replace("+", "%20")
                + "?secret="
                + secret
                + "&issuer="
                + URLEncoder.encode(issuer, StandardCharsets.UTF_8).replace("+", "%20")
                + "&algorithm=SHA1&digits=6&period=30";
    }

    @Transactional
    @Override
    public RecoveryCodesBo confirmEnrollment(Integer userId, String code) {
        secondFactorService.requireEnabled();
        SysUserPo state = support.requireActiveState(userId);
        if (Boolean.TRUE.equals(state.getTotpEnabled())) {
            throw BusinessErrorBuilder.forType(ErrorType.SECOND_FACTOR_ALREADY_ENABLED)
                    .toException();
        }
        if (state.getTotpSecret() == null || state.getTotpSecret().isBlank()) {
            throw BusinessErrorBuilder.forType(ErrorType.SECOND_FACTOR_SECRET_INVALID)
                    .toException();
        }
        String secret = support.decryptSecret(state.getTotpSecret());
        long step = verifyCodeWithWindow(secret, code);
        SysUserPo patch = new SysUserPo();
        patch.setId(userId);
        patch.setTotpEnabled(true);
        patch.setTotpLastUsedStep(step);
        int updated =
                sysUserMapper.update(
                        patch,
                        Wrappers.<SysUserPo>lambdaUpdate()
                                .eq(SysUserPo::getId, userId)
                                .eq(SysUserPo::getTotpEnabled, false));
        if (updated == 0) {
            throw BusinessErrorBuilder.forType(ErrorType.SECOND_FACTOR_CODE_INVALID).toException();
        }
        boolean hasUsablePasskey =
                properties.getPasskey().isEnabled()
                        && passkeyMapper.selectCount(
                                        Wrappers.<SysUserPasskeyPo>lambdaQuery()
                                                .eq(SysUserPasskeyPo::getUserId, userId))
                                > 0;
        return hasUsablePasskey
                ? new RecoveryCodesBo(java.util.List.of())
                : recoveryCodes.regenerate(userId);
    }

    @Transactional
    @Override
    public void disable(Integer userId, boolean allowLastFactorRemoval) {
        secondFactorService.requireEnabled();
        SysUserPo state = support.requireActiveState(userId);
        if (!Boolean.TRUE.equals(state.getTotpEnabled())) {
            return;
        }
        boolean hasUsablePasskey =
                properties.getPasskey().isEnabled()
                        && passkeyMapper.selectCount(
                                        Wrappers.<SysUserPasskeyPo>lambdaQuery()
                                                .eq(SysUserPasskeyPo::getUserId, userId))
                                > 0;
        SecondFactorStatusBo status = secondFactorService.status(userId);
        if (!hasUsablePasskey && status.effectiveRequired() && !allowLastFactorRemoval) {
            throw BusinessErrorBuilder.forType(ErrorType.SECOND_FACTOR_LAST_FACTOR_REQUIRED)
                    .toException();
        }
        SysUserPo patch = new SysUserPo();
        patch.setId(userId);
        patch.setTotpSecret("");
        patch.setTotpEnabled(false);
        patch.setTotpLastUsedStep(null);
        sysUserMapper.updateById(patch);
        if (!hasUsablePasskey) {
            recoveryCodes.clear(userId);
        }
    }

    @Override
    public void verifyCode(Integer userId, String code) {
        secondFactorService.requireEnabled();
        SysUserPo state = support.requireActiveState(userId);
        if (!Boolean.TRUE.equals(state.getTotpEnabled())) {
            throw BusinessErrorBuilder.forType(ErrorType.SECOND_FACTOR_SETUP_REQUIRED)
                    .toException();
        }
        if (state.getTotpSecret() == null || state.getTotpSecret().isBlank()) {
            throw BusinessErrorBuilder.forType(ErrorType.SECOND_FACTOR_SECRET_INVALID)
                    .toException();
        }
        String secret = support.decryptSecret(state.getTotpSecret());
        Long matchedStep = findMatchingStep(secret, code);
        if (matchedStep == null) {
            throw BusinessErrorBuilder.forType(ErrorType.SECOND_FACTOR_CODE_INVALID).toException();
        }
        SysUserPo patch = new SysUserPo();
        patch.setTotpLastUsedStep(matchedStep);
        int updated =
                sysUserMapper.update(
                        patch,
                        Wrappers.<SysUserPo>lambdaUpdate()
                                .eq(SysUserPo::getId, userId)
                                .and(
                                        wrapper ->
                                                wrapper.isNull(SysUserPo::getTotpLastUsedStep)
                                                        .or()
                                                        .lt(
                                                                SysUserPo::getTotpLastUsedStep,
                                                                matchedStep)));
        if (updated == 0) {
            throw BusinessErrorBuilder.forType(ErrorType.SECOND_FACTOR_CODE_INVALID).toException();
        }
    }

    private long verifyCodeWithWindow(String secret, String code) {
        Long matchedStep = findMatchingStep(secret, code);
        if (matchedStep == null) {
            throw BusinessErrorBuilder.forType(ErrorType.SECOND_FACTOR_CODE_INVALID).toException();
        }
        return matchedStep;
    }

    private Long findMatchingStep(String secret, String code) {
        String normalized = code == null ? "" : code.trim();
        if (normalized.length() != 6) {
            return null;
        }
        long currentStep = Instant.now().getEpochSecond() / PERIOD_SECONDS;
        for (long offset = -1; offset <= 1; offset++) {
            long step = currentStep + offset;
            try {
                String expected = codeGenerator.generate(secret, step);
                if (MessageDigest.isEqual(
                        expected.getBytes(StandardCharsets.UTF_8),
                        normalized.getBytes(StandardCharsets.UTF_8))) {
                    return step;
                }
            } catch (Exception ignored) {
                // 生成失败按验证码无效处理，不向调用方暴露密钥细节。
            }
        }
        return null;
    }
}
