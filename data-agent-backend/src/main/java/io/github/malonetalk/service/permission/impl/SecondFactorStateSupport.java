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

import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.mapper.SysUserMapper;
import io.github.malonetalk.model.po.SysUserPo;
import io.github.malonetalk.utils.CredentialEncryptor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 二次验证服务共用的用户状态读取和 TOTP 密钥解密辅助；不执行策略判断。 */
@Component
@RequiredArgsConstructor
public class SecondFactorStateSupport {

    private final SysUserMapper sysUserMapper;
    private final CredentialEncryptor encryptor;

    /** 读取启用用户的最小二次验证状态；不存在或已禁用时按未认证处理。 */
    public SysUserPo requireActiveState(Integer userId) {
        SysUserPo state = userId == null ? null : sysUserMapper.selectSecondFactorState(userId);
        if (state == null || !Integer.valueOf(1).equals(state.getStatus())) {
            throw BusinessErrorBuilder.forType(ErrorType.UNAUTHORIZED).toException();
        }
        return state;
    }

    /** 解密 TOTP 密钥；密文损坏或主密钥不匹配时返回独立业务错误。 */
    public String decryptSecret(String encrypted) {
        return encryptor.decrypt(encrypted, ErrorType.SECOND_FACTOR_SECRET_INVALID);
    }
}
