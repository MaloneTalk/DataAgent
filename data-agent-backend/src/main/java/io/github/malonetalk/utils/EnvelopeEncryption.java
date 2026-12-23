/*
 * Copyright (C) 2026 github.com/MaloneTalk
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
package io.github.malonetalk.utils;

import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.properties.EncryptionProperties;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.springframework.security.crypto.encrypt.AesBytesEncryptor;
import org.springframework.security.crypto.keygen.KeyGenerators;
import org.springframework.stereotype.Component;

/**
 * 数据源密码与模型 API Key 的加密：使用 Spring Security 的 {@link AesBytesEncryptor}
 * （AES-GCM）配合配置的主密钥。密文带 {@code enc:v2:} 前缀入库。
 *
 * <p>不兼容历史明文：{@link #decrypt(String)} 遇到非密文（明文或旧格式）直接抛出
 * {@link ErrorType#ENCRYPTED_VALUE_INVALID} 业务异常，引导用户重新设置。
 */
@Component
public class EnvelopeEncryption {

    private static final String PREFIX = "enc:v2:";

    /** PBKDF2 盐（十六进制）；非机密，固定即可。 */
    private static final String SALT = "446174614167656e74456e6372797074696f6e";

    private final AesBytesEncryptor encryptor;

    public EnvelopeEncryption(EncryptionProperties properties) {
        String masterKey = properties.getMasterKey();
        if (masterKey == null || masterKey.isBlank()) {
            throw new IllegalStateException(
                    "主密钥未配置：请设置 DATA_AGENT_MASTER_KEY（32 字节随机值的 Base64 编码）。"
                            + "配置后不要随意修改，否则已加密的历史数据无法解密。");
        }
        this.encryptor =
                new AesBytesEncryptor(
                        masterKey,
                        SALT,
                        KeyGenerators.secureRandom(16),
                        AesBytesEncryptor.CipherAlgorithm.GCM);
    }

    /** 加密明文；{@code null} 或空串原样返回（部分字段允许为空，如无 API Key 的本地模型）。 */
    public String encrypt(String plaintext) {
        if (plaintext == null || plaintext.isEmpty()) {
            return plaintext;
        }
        byte[] encrypted = encryptor.encrypt(plaintext.getBytes(StandardCharsets.UTF_8));
        return PREFIX + Base64.getEncoder().encodeToString(encrypted);
    }

    /** 解密；遇到非密文（明文或旧格式）抛出业务异常，引导重新设置。 */
    public String decrypt(String value) {
        if (value == null || value.isEmpty()) {
            return value;
        }
        if (!value.startsWith(PREFIX)) {
            throw invalidEncryptedValue();
        }
        try {
            byte[] encrypted = Base64.getDecoder().decode(value.substring(PREFIX.length()));
            return new String(encryptor.decrypt(encrypted), StandardCharsets.UTF_8);
        } catch (RuntimeException e) {
            throw invalidEncryptedValue();
        }
    }

    private BusinessException invalidEncryptedValue() {
        return BusinessErrorBuilder.forType(ErrorType.ENCRYPTED_VALUE_INVALID)
                .message("库中的密码或密钥未加密或已损坏，请重新设置。")
                .toException();
    }
}
