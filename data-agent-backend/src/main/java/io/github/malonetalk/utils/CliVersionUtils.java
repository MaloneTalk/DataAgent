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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** CLI 版本解析与比较；预发布后缀不参与兼容性判断，只比较 major.minor.patch。 */
public final class CliVersionUtils {
    private static final Pattern VERSION_PATTERN =
            Pattern.compile("^(\\d+)\\.(\\d+)\\.(\\d+)(?:[-+].+)?$");

    private CliVersionUtils() {}

    /**
     * 解析版本号并忽略预发布/构建后缀，例如 1.0.4-dev.xxx.1 视为 1.0.4。
     *
     * @param value 请求头或配置中的版本字符串，允许首尾空白
     * @return 合法版本的三段数字；缺失或格式非法时返回 empty
     */
    public static Optional<SemanticVersion> parse(String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        Matcher matcher = VERSION_PATTERN.matcher(value.trim());
        if (!matcher.matches()) {
            return Optional.empty();
        }
        try {
            return Optional.of(
                    new SemanticVersion(
                            Integer.parseInt(matcher.group(1)),
                            Integer.parseInt(matcher.group(2)),
                            Integer.parseInt(matcher.group(3))));
        } catch (NumberFormatException exception) {
            return Optional.empty();
        }
    }

    /** 仅按三段正式版本号比较大小。 */
    public record SemanticVersion(int major, int minor, int patch)
            implements Comparable<SemanticVersion> {
        @Override
        public int compareTo(SemanticVersion other) {
            int result = Integer.compare(major, other.major);
            if (result != 0) {
                return result;
            }
            result = Integer.compare(minor, other.minor);
            return result != 0 ? result : Integer.compare(patch, other.patch);
        }
    }
}
