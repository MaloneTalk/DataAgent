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

import java.util.Locale;

/** SQL 来源映射使用的不带限定符的大小写无关键，不改写对外展示名称。 */
public final class SqlIdentifierUtils {
    private SqlIdentifierUtils() {}

    /** 移除反引号和最后一个点之前的限定符，再转为小写；null 返回空串，不裁剪空白。 */
    public static String unqualifiedKey(String name) {
        if (name == null) return "";
        String unquoted = name.replace("`", "");
        return unquoted.substring(unquoted.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
    }
}
