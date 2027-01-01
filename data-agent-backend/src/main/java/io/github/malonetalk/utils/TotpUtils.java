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
package io.github.malonetalk.utils;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Locale;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * 基于 RFC 4648 Base32 与 RFC 6238 的 TOTP 算法工具。
 *
 * <p>仅负责密钥生成、验证码计算和时间窗口校验；密钥加密、限流及防重放由业务层负责。
 */
public final class TotpUtils {

    public static final int PERIOD_SECONDS = 30;
    public static final int DEFAULT_DIGITS = 6;
    public static final int DEFAULT_WINDOW = 1;

    private static final int SECRET_BYTES = 20;
    private static final char[] BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();

    private TotpUtils() {}

    /** 生成 160 位随机密钥并编码为无填充的 Base32 字符串。 */
    public static String generateSecret() {
        byte[] bytes = new byte[SECRET_BYTES];
        RANDOM.nextBytes(bytes);
        return base32Encode(bytes);
    }

    /** 计算当前时间步对应的 6 位 TOTP 验证码。 */
    public static String generateCode(String secretBase32, long timeStep) {
        return generateCode(secretBase32, timeStep, DEFAULT_DIGITS);
    }

    /**
     * 计算指定时间步和位数的 TOTP 验证码；默认算法为 HMAC-SHA1，周期 30 秒。
     *
     * <p>公开给同包测试使用 RFC 6238 的 8 位测试向量。
     */
    static String generateCode(String secretBase32, long timeStep, int digits) {
        validateCodeParameters(timeStep, digits);
        return generateCodeFromKey(base32Decode(secretBase32), timeStep, digits);
    }

    /** 按当前时间校验验证码，允许前后 1 个时间步；返回匹配的时间步，失败返回 null。 */
    public static Long findMatchingStep(String secretBase32, String code) {
        return findMatchingStep(secretBase32, code, Instant.now().getEpochSecond());
    }

    /** 按指定 epoch 秒校验验证码，便于确定性测试。 */
    static Long findMatchingStep(String secretBase32, String code, long epochSeconds) {
        String normalized = code == null ? "" : code.trim();
        if (normalized.length() != DEFAULT_DIGITS
                || !normalized.chars().allMatch(Character::isDigit)) {
            return null;
        }
        try {
            byte[] secret = base32Decode(secretBase32);
            long currentStep = Math.floorDiv(epochSeconds, PERIOD_SECONDS);
            for (long offset = -DEFAULT_WINDOW; offset <= DEFAULT_WINDOW; offset++) {
                long step = currentStep + offset;
                if (step < 0) {
                    continue;
                }
                String expected = generateCodeFromKey(secret, step, DEFAULT_DIGITS);
                if (MessageDigest.isEqual(
                        expected.getBytes(StandardCharsets.UTF_8),
                        normalized.getBytes(StandardCharsets.UTF_8))) {
                    return step;
                }
            }
        } catch (RuntimeException ignored) {
            // 无效密钥或格式输入按验证码错误处理，不暴露内部异常。
        }
        return null;
    }

    private static String generateCodeFromKey(byte[] secret, long timeStep, int digits) {
        validateCodeParameters(timeStep, digits);
        byte[] counter = ByteBuffer.allocate(8).putLong(timeStep).array();
        byte[] hash = hmacSha1(secret, counter);
        int offset = hash[hash.length - 1] & 0x0F;
        long binary =
                ((long) (hash[offset] & 0x7F) << 24)
                        | ((long) (hash[offset + 1] & 0xFF) << 16)
                        | ((long) (hash[offset + 2] & 0xFF) << 8)
                        | (long) (hash[offset + 3] & 0xFF);
        long modulus = 1;
        for (int i = 0; i < digits; i++) {
            modulus *= 10;
        }
        return String.format(Locale.ROOT, "%0" + digits + "d", binary % modulus);
    }

    private static void validateCodeParameters(long timeStep, int digits) {
        if (digits < 6 || digits > 8) {
            throw new IllegalArgumentException("TOTP digits must be between 6 and 8.");
        }
        if (timeStep < 0) {
            throw new IllegalArgumentException("TOTP time step must not be negative.");
        }
    }

    private static byte[] hmacSha1(byte[] key, byte[] data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(key, "HmacSHA1"));
            return mac.doFinal(data);
        } catch (Exception e) {
            throw new IllegalStateException("HmacSHA1 is unavailable.", e);
        }
    }

    static String base32Encode(byte[] data) {
        StringBuilder result = new StringBuilder();
        int buffer = 0;
        int bits = 0;
        for (byte value : data) {
            buffer = (buffer << 8) | (value & 0xFF);
            bits += 8;
            while (bits >= 5) {
                bits -= 5;
                result.append(BASE32_ALPHABET[(buffer >> bits) & 0x1F]);
            }
            if (bits > 0) {
                buffer &= (1 << bits) - 1;
            } else {
                buffer = 0;
            }
        }
        if (bits > 0) {
            result.append(BASE32_ALPHABET[(buffer << (5 - bits)) & 0x1F]);
        }
        return result.toString();
    }

    static byte[] base32Decode(String value) {
        if (value == null) {
            throw new IllegalArgumentException("Base32 value must not be null.");
        }
        String normalized = value.replaceAll("\\s", "").toUpperCase(Locale.ROOT);
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("Base32 value must not be empty.");
        }
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        int buffer = 0;
        int bits = 0;
        boolean paddingSeen = false;
        for (int i = 0; i < normalized.length(); i++) {
            char c = normalized.charAt(i);
            if (c == '=') {
                paddingSeen = true;
                continue;
            }
            if (paddingSeen) {
                throw new IllegalArgumentException("Invalid Base32 padding.");
            }
            int decoded = decodeBase32Char(c);
            if (decoded < 0) {
                throw new IllegalArgumentException("Invalid Base32 character.");
            }
            buffer = (buffer << 5) | decoded;
            bits += 5;
            if (bits >= 8) {
                bits -= 8;
                output.write((buffer >> bits) & 0xFF);
            }
            if (bits > 0) {
                buffer &= (1 << bits) - 1;
            } else {
                buffer = 0;
            }
        }
        if (bits > 0 && buffer != 0) {
            throw new IllegalArgumentException("Invalid Base32 trailing bits.");
        }
        return output.toByteArray();
    }

    private static int decodeBase32Char(char c) {
        if (c >= 'A' && c <= 'Z') {
            return c - 'A';
        }
        if (c >= '2' && c <= '7') {
            return c - '2' + 26;
        }
        return -1;
    }
}
