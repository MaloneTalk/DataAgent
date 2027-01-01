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
package io.github.malonetalk.model.converter;

import io.github.malonetalk.model.bo.PasskeyCredentialBo;
import io.github.malonetalk.model.bo.PasskeyOptionsBo;
import io.github.malonetalk.model.bo.PasskeyRegistrationResultBo;
import io.github.malonetalk.model.bo.SecondFactorApprovalBo;
import io.github.malonetalk.model.bo.SecondFactorStatusBo;
import io.github.malonetalk.model.bo.SecondFactorVerificationBo;
import io.github.malonetalk.model.bo.SecondFactorVerificationStatusBo;
import io.github.malonetalk.model.bo.StepUpBo;
import io.github.malonetalk.model.bo.TotpSetupBo;
import io.github.malonetalk.model.vo.PasskeyCredentialVo;
import io.github.malonetalk.model.vo.PasskeyOptionsVo;
import io.github.malonetalk.model.vo.PasskeyRegistrationResultVo;
import io.github.malonetalk.model.vo.SecondFactorApprovalVo;
import io.github.malonetalk.model.vo.SecondFactorStatusVo;
import io.github.malonetalk.model.vo.SecondFactorVerificationStatusVo;
import io.github.malonetalk.model.vo.SecondFactorVerificationVo;
import io.github.malonetalk.model.vo.StepUpVo;
import io.github.malonetalk.model.vo.TotpSetupVo;
import java.util.List;
import org.springframework.stereotype.Component;

/** 二次验证业务模型与 HTTP 响应之间的转换。 */
@Component
public class SecondFactorConverter {

    public PasskeyCredentialVo toVo(PasskeyCredentialBo value) {
        return new PasskeyCredentialVo(
                value.id(), value.name(), value.createTime(), value.lastUsedAt());
    }

    public PasskeyOptionsVo toVo(PasskeyOptionsBo value) {
        return new PasskeyOptionsVo(value.challengeToken(), value.publicKey());
    }

    public PasskeyRegistrationResultVo toVo(PasskeyRegistrationResultBo value) {
        return new PasskeyRegistrationResultVo(toVo(value.credential()), value.recoveryCodes());
    }

    public SecondFactorStatusVo toVo(SecondFactorStatusBo value) {
        List<PasskeyCredentialVo> passkeys = value.passkeys().stream().map(this::toVo).toList();
        return new SecondFactorStatusVo(
                value.enabled(),
                value.roleForced(),
                value.superAdminForced(),
                value.forcedBy(),
                value.roleName(),
                value.userEnabled(),
                value.effectiveRequired(),
                value.setupRequired(),
                value.totpEnabled(),
                value.passkeyEnabled(),
                passkeys,
                value.recoveryCodeCount());
    }

    public SecondFactorVerificationVo toVo(SecondFactorVerificationBo value) {
        return new SecondFactorVerificationVo(
                value.verificationId(),
                value.verificationUrl(),
                value.userCode(),
                value.pollSecret(),
                value.expiresAt());
    }

    public SecondFactorVerificationStatusVo toVo(SecondFactorVerificationStatusBo value) {
        return new SecondFactorVerificationStatusVo(
                value.status(), value.stepUp() == null ? null : toVo(value.stepUp()));
    }

    public SecondFactorApprovalVo toVo(SecondFactorApprovalBo value) {
        return new SecondFactorApprovalVo(
                value.verificationId(), value.userCode(), value.status(), value.expiresAt());
    }

    public StepUpVo toVo(StepUpBo value) {
        return new StepUpVo(value.token(), value.expiresAt());
    }

    public TotpSetupVo toVo(TotpSetupBo value) {
        return new TotpSetupVo(value.secret(), value.otpauthUri());
    }
}
