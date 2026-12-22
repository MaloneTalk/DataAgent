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

import io.github.malonetalk.properties.EncryptionProperties;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * AES-256-GCM 信封加密：每次用随机数据密钥（DEK）加密明文，再用固定主密钥（KEK）加密该 DEK，
 * 将两份密文、两个 nonce 封装成单个字符串入库。GCM 的认证标签已包含在密文末尾，解密时自动校验。
 *
 * <p>密文带 {@code enc:v1:} 前缀；{@link #decrypt(String)} 对不带前缀的值原样返回，
 * 因此可安全兼容历史明文数据及测试连接时临时传入的明文。
 */
@Component
public class EnvelopeEncryption {

    private static final String PREFIX = "enc:v1:";
    private static final String CIPHER = "AES/GCM/NoPadding";
    private static final int GCM_TAG_BITS = 128;
    private static final int NONCE_BYTES = 12;
    private static final int DEK_BYTES = 32;
    private static final byte[] AAD = "data-agent:envelope:v1".getBytes(StandardCharsets.UTF_8);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final byte[] masterKey;

    public EnvelopeEncryption(EncryptionProperties properties) {
        String encoded = properties.getMasterKey();
        if (encoded == null || encoded.isBlank()) {
            throw new IllegalStateException(
                    "主密钥未配置：请设置 DATA_AGENT_MASTER_KEY（32 字节随机值的 Base64 编码）。"
                            + "配置后不要随意修改，否则已加密的历史数据无法解密。");
        }
        byte[] decoded = Base64.getDecoder().decode(encoded);
        if (decoded.length != DEK_BYTES) {
            throw new IllegalStateException(
                    "主密钥长度错误：AES-256 需要 32 字节，当前为 " + decoded.length + " 字节。");
        }
        this.masterKey = decoded;
    }

    /** 加密明文；{@code null} 或空串原样返回（部分字段允许为空，如无 API Key 的本地模型）。 */
    public String encrypt(String plaintext) {
        if (plaintext == null || plaintext.isEmpty()) {
            return plaintext;
        }
        byte[] dek = randomBytes(DEK_BYTES);
        byte[] dataNonce = randomBytes(NONCE_BYTES);
        byte[] dekNonce = randomBytes(NONCE_BYTES);
        byte[] ciphertext =
                gcmEncrypt(
                        new SecretKeySpec(dek, "AES"),
                        dataNonce,
                        plaintext.getBytes(StandardCharsets.UTF_8));
        byte[] encryptedDek = gcmEncrypt(new SecretKeySpec(masterKey, "AES"), dekNonce, dek);
        return PREFIX
                + b64(encryptedDek)
                + "."
                + b64(dekNonce)
                + "."
                + b64(ciphertext)
                + "."
                + b64(dataNonce);
    }

    /** 解密；对非密文（明文或历史数据）原样返回，保证幂等。 */
    public String decrypt(String value) {
        if (value == null || !value.startsWith(PREFIX)) {
            return value;
        }
        String[] parts = value.substring(PREFIX.length()).split("\\.");
        if (parts.length != 4) {
            throw new IllegalStateException("密文格式错误，无法解密。");
        }
        byte[] encryptedDek = unb64(parts[0]);
        byte[] dekNonce = unb64(parts[1]);
        byte[] ciphertext = unb64(parts[2]);
        byte[] dataNonce = unb64(parts[3]);
        // 长度校验，拒绝畸形密文进入解密。
        if (dekNonce.length != NONCE_BYTES || dataNonce.length != NONCE_BYTES) {
            throw new IllegalStateException("密文格式错误：nonce 长度非法。");
        }
        if (encryptedDek.length != DEK_BYTES + GCM_TAG_BITS / 8) {
            throw new IllegalStateException("密文格式错误：数据密钥长度非法。");
        }
        if (ciphertext.length < GCM_TAG_BITS / 8) {
            throw new IllegalStateException("密文格式错误：业务密文缺少认证标签。");
        }
        byte[] dek = gcmDecrypt(new SecretKeySpec(masterKey, "AES"), dekNonce, encryptedDek);
        byte[] plaintext = gcmDecrypt(new SecretKeySpec(dek, "AES"), dataNonce, ciphertext);
        return new String(plaintext, StandardCharsets.UTF_8);
    }

    private byte[] gcmEncrypt(SecretKeySpec key, byte[] nonce, byte[] plaintext) {
        try {
            Cipher cipher = Cipher.getInstance(CIPHER);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, nonce));
            cipher.updateAAD(AAD);
            return cipher.doFinal(plaintext);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("信封加密失败。", e);
        }
    }

    private byte[] gcmDecrypt(SecretKeySpec key, byte[] nonce, byte[] ciphertext) {
        try {
            Cipher cipher = Cipher.getInstance(CIPHER);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, nonce));
            cipher.updateAAD(AAD);
            return cipher.doFinal(ciphertext);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("解密失败：主密钥或密文不匹配。", e);
        }
    }

    private static byte[] randomBytes(int length) {
        byte[] bytes = new byte[length];
        RANDOM.nextBytes(bytes);
        return bytes;
    }

    private static String b64(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static byte[] unb64(String value) {
        try {
            return Base64.getUrlDecoder().decode(value);
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("密文格式错误：Base64 解码失败。", e);
        }
    }
}
