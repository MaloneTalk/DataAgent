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

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * 密码哈希：spring-security-crypto 的 {@link BCryptPasswordEncoder}（BCrypt，盐与代价因子编码在结果串中）。
 */
public final class PasswordUtils {

    private static final PasswordEncoder ENCODER = new BCryptPasswordEncoder();

    private PasswordUtils() {}

    /**
     * 为明文密码生成包含随机盐的 BCrypt 哈希；不裁剪密码中的空白。
     *
     * @throws IllegalArgumentException 密码为 null 或仅包含空白
     */
    public static String hash(String password) {
        if (password == null || password.isBlank()) {
            throw new IllegalArgumentException("Password must not be blank.");
        }
        return ENCODER.encode(password);
    }

    /**
     * 校验明文密码与 BCrypt 哈希；存储串为 null、空串或非 BCrypt 格式时返回 false。
     *
     * @throws IllegalArgumentException 明文密码为 null
     */
    public static boolean verify(String password, String stored) {
        return ENCODER.matches(password, stored);
    }
}
