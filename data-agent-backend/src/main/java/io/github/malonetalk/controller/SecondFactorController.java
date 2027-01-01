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

import io.github.malonetalk.annotation.LoginRequired;
import io.github.malonetalk.model.converter.SecondFactorConverter;
import io.github.malonetalk.model.dto.PasskeyAssertionDto;
import io.github.malonetalk.model.dto.PasskeyRegisterVerifyDto;
import io.github.malonetalk.model.dto.PasswordConfirmDto;
import io.github.malonetalk.model.dto.SecondFactorPreferenceDto;
import io.github.malonetalk.model.dto.TotpCodeDto;
import io.github.malonetalk.model.holder.UserContextHolder;
import io.github.malonetalk.model.vo.BooleanVo;
import io.github.malonetalk.model.vo.ListVo;
import io.github.malonetalk.model.vo.PasskeyOptionsVo;
import io.github.malonetalk.model.vo.PasskeyRegistrationResultVo;
import io.github.malonetalk.model.vo.RecoveryCodesVo;
import io.github.malonetalk.model.vo.SecondFactorApprovalVo;
import io.github.malonetalk.model.vo.SecondFactorStatusVo;
import io.github.malonetalk.model.vo.StepUpVo;
import io.github.malonetalk.model.vo.TotpSetupVo;
import io.github.malonetalk.service.permission.PasskeyService;
import io.github.malonetalk.service.permission.RecoveryCodeService;
import io.github.malonetalk.service.permission.SecondFactorService;
import io.github.malonetalk.service.permission.SecondFactorVerificationService;
import io.github.malonetalk.service.permission.TotpService;
import io.github.malonetalk.service.ratelimit.RateLimitService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 当前登录用户的二次验证管理与验证入口；不接受目标用户 ID，管理员不能操作其他用户 2FA。 */
@RestController
@AllArgsConstructor
@RequestMapping("/api/auth/2fa")
@LoginRequired
public class SecondFactorController {

    private final SecondFactorService secondFactorService;
    private final TotpService totpService;
    private final RecoveryCodeService recoveryCodeService;
    private final PasskeyService passkeyService;
    private final SecondFactorVerificationService verificationService;
    private final SecondFactorConverter converter;
    private final RateLimitService rateLimitService;
    private final UserContextHolder holder;

    @GetMapping("/status")
    public SecondFactorStatusVo status() {
        return converter.toVo(secondFactorService.status(userId()));
    }

    @PutMapping("/preference")
    public SecondFactorStatusVo updatePreference(
            @Valid @RequestBody SecondFactorPreferenceDto dto,
            @RequestHeader(value = SecondFactorService.STEP_UP_HEADER, required = false)
                    String stepUpToken) {
        return converter.toVo(
                secondFactorService.updatePreference(
                        userId(), Boolean.TRUE.equals(dto.enabled()), dto.password(), stepUpToken));
    }

    @PostMapping("/totp/setup")
    public TotpSetupVo setupTotp(
            @RequestBody(required = false) PasswordConfirmDto dto,
            @RequestHeader(value = SecondFactorService.STEP_UP_HEADER, required = false)
                    String stepUpToken) {
        Integer userId = userId();
        secondFactorService.requireManagementProof(
                userId, dto == null ? null : dto.password(), stepUpToken, true);
        return converter.toVo(totpService.startEnrollment(userId));
    }

    @PostMapping("/totp/enrollment")
    public TotpSetupVo viewTotpEnrollment(
            @RequestBody(required = false) PasswordConfirmDto dto,
            @RequestHeader(value = SecondFactorService.STEP_UP_HEADER, required = false)
                    String stepUpToken) {
        Integer userId = userId();
        secondFactorService.requireManagementProof(
                userId, dto == null ? null : dto.password(), stepUpToken, false);
        return converter.toVo(totpService.currentEnrollment(userId));
    }

    @PostMapping("/totp/confirm")
    public RecoveryCodesVo confirmTotp(@Valid @RequestBody TotpCodeDto dto) {
        return new RecoveryCodesVo(totpService.confirmEnrollment(userId(), dto.code()).codes());
    }

    @PostMapping("/totp/disable")
    public BooleanVo disableTotp(
            @RequestBody(required = false) PasswordConfirmDto dto,
            @RequestHeader(value = SecondFactorService.STEP_UP_HEADER, required = false)
                    String stepUpToken) {
        Integer userId = userId();
        String method =
                secondFactorService.requireManagementProof(
                        userId, dto == null ? null : dto.password(), stepUpToken, true);
        totpService.disable(userId, SecondFactorService.METHOD_RECOVERY_CODE.equals(method));
        return BooleanVo.TRUE;
    }

    @PostMapping("/totp/verify")
    public StepUpVo verifyTotp(@Valid @RequestBody TotpCodeDto dto, HttpServletRequest request) {
        Integer userId = userId();
        rateLimit("second-factor-totp", userId, request);
        totpService.verifyCode(userId, dto.code());
        return converter.toVo(
                secondFactorService.issueStepUp(userId, SecondFactorService.METHOD_TOTP));
    }

    @PostMapping("/recovery-codes/verify")
    public StepUpVo verifyRecoveryCode(
            @Valid @RequestBody TotpCodeDto dto, HttpServletRequest request) {
        Integer userId = userId();
        rateLimit("second-factor-recovery", userId, request);
        recoveryCodeService.verifyAndConsume(userId, dto.code());
        return converter.toVo(
                secondFactorService.issueStepUp(userId, SecondFactorService.METHOD_RECOVERY_CODE));
    }

    @PostMapping("/recovery-codes/regenerate")
    public RecoveryCodesVo regenerateRecoveryCodes(
            @RequestBody(required = false) PasswordConfirmDto dto,
            @RequestHeader(value = SecondFactorService.STEP_UP_HEADER, required = false)
                    String stepUpToken) {
        Integer userId = userId();
        secondFactorService.requireManagementProof(
                userId, dto == null ? null : dto.password(), stepUpToken, true);
        return new RecoveryCodesVo(recoveryCodeService.regenerate(userId).codes());
    }

    @PostMapping("/passkey/register/options")
    public PasskeyOptionsVo passkeyRegistrationOptions(
            @RequestBody(required = false) PasswordConfirmDto dto,
            @RequestHeader(value = SecondFactorService.STEP_UP_HEADER, required = false)
                    String stepUpToken) {
        Integer userId = userId();
        secondFactorService.requireManagementProof(
                userId, dto == null ? null : dto.password(), stepUpToken, true);
        return converter.toVo(passkeyService.registrationOptions(userId));
    }

    @PostMapping("/passkey/register/verify")
    public PasskeyRegistrationResultVo verifyPasskeyRegistration(
            @Valid @RequestBody PasskeyRegisterVerifyDto dto) {
        return converter.toVo(passkeyService.verifyRegistration(userId(), dto));
    }

    @PostMapping("/passkey/verify/options")
    public PasskeyOptionsVo passkeyAuthenticationOptions() {
        return converter.toVo(passkeyService.authenticationOptions(userId()));
    }

    @PostMapping("/passkey/verify")
    public StepUpVo verifyPasskey(
            @Valid @RequestBody PasskeyAssertionDto dto, HttpServletRequest request) {
        Integer userId = userId();
        rateLimit("second-factor-passkey", userId, request);
        passkeyService.verifyAssertion(userId, dto);
        return converter.toVo(
                secondFactorService.issueStepUp(userId, SecondFactorService.METHOD_PASSKEY));
    }

    @GetMapping("/passkeys")
    public ListVo<?> passkeys() {
        return new ListVo<>(passkeyService.list(userId()).stream().map(converter::toVo).toList());
    }

    @PostMapping("/passkey/{id}/remove")
    public BooleanVo removePasskey(
            @PathVariable Long id,
            @RequestBody(required = false) PasswordConfirmDto dto,
            @RequestHeader(value = SecondFactorService.STEP_UP_HEADER, required = false)
                    String stepUpToken) {
        Integer userId = userId();
        String method =
                secondFactorService.requireManagementProof(
                        userId, dto == null ? null : dto.password(), stepUpToken, true);
        passkeyService.remove(userId, id, SecondFactorService.METHOD_RECOVERY_CODE.equals(method));
        return BooleanVo.TRUE;
    }

    @GetMapping("/verification-sessions/{id}")
    public SecondFactorApprovalVo describeVerification(@PathVariable String id) {
        return converter.toVo(verificationService.describe(userId(), id));
    }

    @PostMapping("/verification-sessions/{id}/approve")
    public BooleanVo approveVerification(
            @PathVariable String id,
            @RequestHeader(value = SecondFactorService.STEP_UP_HEADER, required = false)
                    String stepUpToken) {
        Integer userId = userId();
        secondFactorService.requireValidStepUp(userId, stepUpToken);
        verificationService.approve(userId, id);
        return BooleanVo.TRUE;
    }

    private Integer userId() {
        return holder.checkAndGet().userId();
    }

    private void rateLimit(String policy, Integer userId, HttpServletRequest request) {
        rateLimitService.requireAllowed(policy, userId + "|" + request.getRemoteAddr());
    }
}
