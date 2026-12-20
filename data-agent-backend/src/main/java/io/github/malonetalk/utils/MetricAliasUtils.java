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

import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** 统一指标别名在保存、匹配和澄清确认时的文本归一化与去重规则。 */
public final class MetricAliasUtils {
    private static final Pattern SEPARATORS = Pattern.compile("[,、;/|\\r\\n]+");
    private static final Pattern SPACES = Pattern.compile("(?U)\\s+");
    private static final Pattern DISPLAY_SPACES = Pattern.compile("[\\t\\x0B\\f ]+");

    private MetricAliasUtils() {}

    /** 生成匹配键：null 视为空串，执行 NFKC 归一化、裁剪边界并合并空白，再转为小写。 */
    public static String normalize(String value) {
        return fold(display(value));
    }

    private static String fold(String text) {
        return SPACES.matcher(text).replaceAll(" ").toLowerCase(Locale.ROOT);
    }

    /**
     * 按逗号、顿号、分号、斜杠、竖线或换行拆分别名，忽略空项并按匹配键去重。
     * 保留第一次出现的显示大小写和顺序，返回不可变列表；null 或空白输入返回空列表。
     */
    public static List<String> aliases(String value) {
        var distinct = new LinkedHashMap<String, String>();
        splitAliases(value).forEach(alias -> distinct.putIfAbsent(fold(alias), alias));
        return List.copyOf(distinct.values());
    }

    /** 将归一化且去重的显示别名用逗号加空格拼接，用于持久化；null 或空白输入返回空串。 */
    public static String canonicalize(String value) {
        return String.join(", ", aliases(value));
    }

    /** 指标目录匹配只需规范化的检索词，复用别名分隔规则并避免重复转换。 */
    public static List<String> searchTerms(String name, String aliases) {
        return Stream.concat(Stream.of(display(name)), splitAliases(aliases))
                .map(MetricAliasUtils::fold)
                .filter(term -> !term.isEmpty())
                .distinct()
                .toList();
    }

    private static Stream<String> splitAliases(String value) {
        if (value == null || value.isBlank()) return Stream.empty();
        return SEPARATORS
                .splitAsStream(display(value))
                .map(String::strip)
                .filter(alias -> !alias.isEmpty());
    }

    private static String display(String value) {
        String normalized =
                Normalizer.normalize(Optional.ofNullable(value).orElse(""), Normalizer.Form.NFKC)
                        .strip();
        return DISPLAY_SPACES.matcher(normalized).replaceAll(" ");
    }
}
