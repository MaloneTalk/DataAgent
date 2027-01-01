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

import io.github.malonetalk.model.bo.SecondFactorApprovalBo;
import io.github.malonetalk.model.bo.SecondFactorVerificationBo;
import io.github.malonetalk.model.bo.SecondFactorVerificationStatusBo;

/** CLI/外部 Agent 浏览器二次验证会话业务契约。 */
public interface SecondFactorVerificationService {

    /** 为 PAT 用户创建短时浏览器验证会话，返回验证地址、用户码和一次性轮询密钥。 */
    SecondFactorVerificationBo create(Integer userId, Long patId, String toolName);

    /** 轮询验证结果；首次获得批准时消费会话并返回 step-up token。 */
    SecondFactorVerificationStatusBo poll(
            Integer userId, Long patId, String verificationId, String pollSecret);

    /** 浏览器查看验证会话；要求当前登录用户与发起 PAT 的用户一致。 */
    SecondFactorApprovalBo describe(Integer userId, String verificationId);

    /** 浏览器完成二次验证后批准会话。 */
    void approve(Integer userId, String verificationId);
}
