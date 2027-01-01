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
package io.github.malonetalk.controller.cli;

import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.interceptor.AgentAuthInterceptor;
import io.github.malonetalk.model.bo.UserPatBo;
import io.github.malonetalk.model.converter.SecondFactorConverter;
import io.github.malonetalk.model.dto.SecondFactorVerificationCreateDto;
import io.github.malonetalk.model.dto.TotpCodeDto;
import io.github.malonetalk.model.vo.SecondFactorStatusVo;
import io.github.malonetalk.model.vo.SecondFactorVerificationStatusVo;
import io.github.malonetalk.model.vo.SecondFactorVerificationVo;
import io.github.malonetalk.model.vo.StepUpVo;
import io.github.malonetalk.service.permission.RecoveryCodeService;
import io.github.malonetalk.service.permission.SecondFactorService;
import io.github.malonetalk.service.permission.SecondFactorVerificationService;
import io.github.malonetalk.service.permission.TotpService;
import io.github.malonetalk.service.ratelimit.RateLimitService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** PAT 认证的二次验证入口；供 CLI/外部 Agent 换取短时 step-up token 或浏览器验证会话。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/agent/2fa")
public class AgentSecondFactorController {

    private final SecondFactorService secondFactorService;
    private final SecondFactorVerificationService verificationService;
    private final TotpService totpService;
    private final RecoveryCodeService recoveryCodeService;
    private final SecondFactorConverter converter;
    private final RateLimitService rateLimitService;

    @GetMapping("/status")
    public SecondFactorStatusVo status(HttpServletRequest request) {
        return converter.toVo(secondFactorService.status(pat(request).userId()));
    }

    @PostMapping("/totp/verify")
    public StepUpVo verifyTotp(@Valid @RequestBody TotpCodeDto dto, HttpServletRequest request) {
        UserPatBo pat = pat(request);
        rateLimit("second-factor-totp", pat.userId(), request);
        totpService.verifyCode(pat.userId(), dto.code());
        return converter.toVo(
                secondFactorService.issueStepUp(pat.userId(), SecondFactorService.METHOD_TOTP));
    }

    @PostMapping("/recovery-codes/verify")
    public StepUpVo verifyRecoveryCode(
            @Valid @RequestBody TotpCodeDto dto, HttpServletRequest request) {
        UserPatBo pat = pat(request);
        rateLimit("second-factor-recovery", pat.userId(), request);
        recoveryCodeService.verifyAndConsume(pat.userId(), dto.code());
        return converter.toVo(
                secondFactorService.issueStepUp(
                        pat.userId(), SecondFactorService.METHOD_RECOVERY_CODE));
    }

    @PostMapping("/verification-sessions")
    public SecondFactorVerificationVo createVerificationSession(
            @RequestBody(required = false) SecondFactorVerificationCreateDto dto,
            HttpServletRequest request) {
        UserPatBo pat = pat(request);
        return converter.toVo(
                verificationService.create(
                        pat.userId(), pat.id(), dto == null ? null : dto.toolName()));
    }

    @GetMapping("/verification-sessions/{id}")
    public SecondFactorVerificationStatusVo pollVerificationSession(
            @PathVariable String id, @RequestParam String pollSecret, HttpServletRequest request) {
        UserPatBo pat = pat(request);
        return converter.toVo(verificationService.poll(pat.userId(), pat.id(), id, pollSecret));
    }

    private UserPatBo pat(HttpServletRequest request) {
        Object attribute = request.getAttribute(AgentAuthInterceptor.AUTHENTICATED_PAT_ATTRIBUTE);
        if (attribute instanceof UserPatBo pat) {
            return pat;
        }
        throw BusinessErrorBuilder.forType(ErrorType.UNAUTHORIZED).toException();
    }

    private void rateLimit(String policy, Integer userId, HttpServletRequest request) {
        rateLimitService.requireAllowed(policy, userId + "|" + request.getRemoteAddr());
    }
}
