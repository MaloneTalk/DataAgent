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

import jakarta.servlet.http.HttpServletRequest;

/** 从 Authorization 请求头读取 Bearer Token。 */
public final class BearerTokenUtils {

    private static final String PREFIX = "Bearer ";

    private BearerTokenUtils() {}

    /**
     * 忽略 Bearer 前缀大小写，并裁剪请求头及 token 首尾空白；缺少有效 Bearer 内容时返回 null。
     *
     * @throws NullPointerException 请求对象为 null
     */
    public static String extract(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header == null || header.isBlank()) {
            return null;
        }
        String trimmed = header.trim();
        if (trimmed.length() > PREFIX.length()
                && trimmed.regionMatches(true, 0, PREFIX, 0, PREFIX.length())) {
            return trimmed.substring(PREFIX.length()).trim();
        }
        return null;
    }
}
