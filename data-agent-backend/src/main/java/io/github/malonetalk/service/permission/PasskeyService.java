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

import io.github.malonetalk.model.bo.PasskeyCredentialBo;
import io.github.malonetalk.model.bo.PasskeyOptionsBo;
import io.github.malonetalk.model.bo.PasskeyRegistrationResultBo;
import io.github.malonetalk.model.dto.PasskeyAssertionDto;
import io.github.malonetalk.model.dto.PasskeyRegisterVerifyDto;
import java.util.List;

/** Passkey 注册、断言验证和凭证管理业务契约。 */
public interface PasskeyService {

    /** 生成 Passkey 注册选项和无状态挑战 token；全局开关关闭或配置无效时拒绝。 */
    PasskeyOptionsBo registrationOptions(Integer userId);

    /** 验证并保存 Passkey 注册凭证；首次绑定因子时返回一次性恢复码。 */
    PasskeyRegistrationResultBo verifyRegistration(
            Integer userId, PasskeyRegisterVerifyDto request);

    /** 生成 Passkey 断言选项和无状态挑战 token。 */
    PasskeyOptionsBo authenticationOptions(Integer userId);

    /** 验证 Passkey 断言并更新签名计数器与最近使用时间。 */
    void verifyAssertion(Integer userId, PasskeyAssertionDto request);

    /** 返回当前用户绑定的 Passkey 凭证摘要。 */
    List<PasskeyCredentialBo> list(Integer userId);

    /** 删除当前用户的指定 Passkey；策略要求时拒绝删除最后一个验证因子。 */
    default void remove(Integer userId, Long id) {
        remove(userId, id, false);
    }

    /** 删除指定 Passkey；allowLastFactorRemoval 为 true 时允许恢复码流程替换最后一个因子。 */
    void remove(Integer userId, Long id, boolean allowLastFactorRemoval);
}
