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

import io.github.malonetalk.model.bo.RecoveryCodesBo;
import io.github.malonetalk.model.bo.TotpSetupBo;

/** TOTP 绑定与验证业务契约；密钥加密保存并通过时间步防重放。 */
public interface TotpService {

    /** 生成待确认 TOTP 密钥并返回密钥与 otpauth URI；已启用时拒绝重复绑定。 */
    TotpSetupBo startEnrollment(Integer userId);

    /** 返回当前已启用 TOTP 的密钥与 otpauth URI，供通过二次验证后重新查看绑定二维码。 */
    TotpSetupBo currentEnrollment(Integer userId);

    /** 确认待绑定密钥的验证码并启用 TOTP；首次绑定因子时同时生成恢复码。 */
    RecoveryCodesBo confirmEnrollment(Integer userId, String code);

    /** 关闭 TOTP；策略要求保留因子时拒绝删除最后一个因子。 */
    default void disable(Integer userId) {
        disable(userId, false);
    }

    /** 关闭 TOTP；allowLastFactorRemoval 为 true 时允许恢复码流程替换最后一个因子。 */
    void disable(Integer userId, boolean allowLastFactorRemoval);

    /** 校验已启用 TOTP 的验证码并原子推进防重放时间步。 */
    void verifyCode(Integer userId, String code);
}
