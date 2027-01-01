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
package io.github.malonetalk.service.permission;

import io.github.malonetalk.model.bo.SecondFactorStatusBo;
import io.github.malonetalk.model.bo.StepUpBo;
import io.github.malonetalk.model.bo.UserContextBo;

/** 二次验证策略、step-up token 与用户个人开关业务契约。 */
public interface SecondFactorService {

    /** 请求头名称；敏感操作通过该头携带 step-up JWT。 */
    String STEP_UP_HEADER = "X-Step-Up-Token";

    String METHOD_TOTP = "totp";
    String METHOD_PASSKEY = "passkey";
    String METHOD_RECOVERY_CODE = "recovery_code";
    String METHOD_CLI_VERIFICATION = "cli-verification";

    /** 确认当前部署已开启二次验证机制；关闭时抛出 SECOND_FACTOR_DISABLED。 */
    void requireEnabled();

    /** 返回当前用户的角色策略、绑定状态、Passkey 列表和恢复码剩余数量。 */
    SecondFactorStatusBo status(Integer userId);

    /** 按角色和用户策略判断当前敏感操作是否必须 step-up；不满足时抛出对应业务错误。 */
    void requireSatisfied(UserContextBo user, String rawStepUpToken);

    /** 校验指定用户已绑定因子时的 step-up 证明，不判断当前操作策略。 */
    void requireValidStepUp(Integer userId, String rawStepUpToken);

    /** 校验管理 2FA 的操作者身份：已绑定因子时要求 step-up，未绑定时校验当前密码，默认不允许恢复码。 */
    default String requireManagementProof(Integer userId, String password, String rawStepUpToken) {
        return requireManagementProof(userId, password, rawStepUpToken, false);
    }

    /** 校验因子管理证明并返回认证方式；allowRecovery 决定是否接受恢复码签发的受限证明。 */
    String requireManagementProof(
            Integer userId, String password, String rawStepUpToken, boolean allowRecovery);

    /** 为已完成二次验证的用户签发 step-up JWT。 */
    StepUpBo issueStepUp(Integer userId, String method);

    /** 修改当前用户的个人强制开关；角色强制时拒绝。 */
    SecondFactorStatusBo updatePreference(
            Integer userId, boolean enabled, String password, String rawStepUpToken);

    /** 判断用户是否已绑定 TOTP 或 Passkey；恢复码不计为独立因子。 */
    boolean hasBoundFactor(Integer userId);
}
