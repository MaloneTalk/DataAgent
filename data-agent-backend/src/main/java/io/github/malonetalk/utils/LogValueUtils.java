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

import java.util.Optional;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** 日志标识字段的统一输出边界，避免记录对象内容或由外部输入插入额外日志字段。 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class LogValueUtils {
    private static final int MAX_IDENTIFIER_LENGTH = 96;

    /** 只接受文本、数字或 UUID 标识，展开 Optional 后限制长度并替换非标识字符。 */
    public static String identifier(Object value) {
        if (value instanceof Optional<?> optional) return identifier(optional.orElse(null));
        if (!(value instanceof CharSequence || value instanceof Number || value instanceof UUID))
            return "-";
        String text = value.toString();
        if (text.isBlank()) return "-";
        return text.substring(0, Math.min(text.length(), MAX_IDENTIFIER_LENGTH))
                .replaceAll("[^a-zA-Z0-9._:-]", "_");
    }
}
