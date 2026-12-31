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

import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/** 统一指标别名在保存、匹配和澄清确认时的文本归一化与去重规则。 */
public final class MetricAliasUtils {
    private static final Pattern SEPARATORS = Pattern.compile("[,、;/|\\r\\n]+");
    private static final Pattern SPACES = Pattern.compile("(?U)\\s+");
    private static final Pattern DISPLAY_SPACES = Pattern.compile("[\\t\\x0B\\f ]+");
    private static final Pattern TRAILING_NOTE = Pattern.compile("\\([^()]+\\)$");

    private MetricAliasUtils() {}

    /** 生成匹配键：null 视为空串，执行 NFKC 归一化、裁剪边界并合并空白，再转为小写。 */
    public static String normalize(String value) {
        return value == null ? "" : fold(Normalizer.normalize(value, Normalizer.Form.NFKC).strip());
    }

    private static String fold(String text) {
        // 括注旁的排版空格不应使完整名称退化为简称匹配。
        String folded = SPACES.matcher(text).replaceAll(" ").toLowerCase(Locale.ROOT);
        if (folded.indexOf(' ') < 0) return folded;
        return folded.replace(" (", "(").replace("( ", "(").replace(" )", ")");
    }

    /**
     * 按逗号、顿号、分号、斜杠、竖线或换行拆分别名，忽略空项并按匹配键去重。
     * 保留第一次出现的显示大小写和顺序，返回不可变列表；null 或空白输入返回空列表。
     */
    public static List<String> aliases(String value) {
        var distinct = new LinkedHashMap<String, String>();
        forEachAlias(
                value,
                alias -> {
                    String display = DISPLAY_SPACES.matcher(alias).replaceAll(" ");
                    distinct.putIfAbsent(fold(display), display);
                });
        return List.copyOf(distinct.values());
    }

    /** 将归一化且去重的显示别名用逗号加空格拼接，用于持久化；null 或空白输入返回空串。 */
    public static String canonicalize(String value) {
        return String.join(", ", aliases(value));
    }

    /** 只截掉正式名称末尾的括注，简称与正式名称同样需要参与重名确认。 */
    public static Optional<String> shortName(String normalizedName) {
        if (!normalizedName.endsWith(")")) return Optional.empty();
        var note = TRAILING_NOTE.matcher(normalizedName);
        if (!note.find()) return Optional.empty();
        return Optional.of(normalizedName.substring(0, note.start()).strip())
                .filter(MetricAliasUtils::isPhrase);
    }

    /** 按 Unicode 码点判断，避免一个补充平面的汉字被当成两个字符。 */
    public static boolean isPhrase(String term) {
        return !term.isEmpty() && term.length() > Character.charCount(term.codePointAt(0));
    }

    /** 英文缩写两端不能紧接字母、数字或下划线，中文可直接与英文相邻。 */
    public static boolean hasBoundaries(String query, String term, int start, int end) {
        return (!isIdentifier(term.charAt(0))
                        || start == 0
                        || !isIdentifier(query.charAt(start - 1)))
                && (!isIdentifier(term.charAt(term.length() - 1))
                        || end == query.length()
                        || !isIdentifier(query.charAt(end)));
    }

    private static boolean isIdentifier(char value) {
        return value >= 'a' && value <= 'z' || value >= '0' && value <= '9' || value == '_';
    }

    /** 先切分别名再合并空白，保留换行分隔符。检索时只给命中的词分配索引条目。 */
    public static void forEachSearchAlias(String value, Consumer<String> consumer) {
        forEachAlias(value, alias -> consumer.accept(fold(alias)));
    }

    private static void forEachAlias(String value, Consumer<String> consumer) {
        if (value == null || value.isBlank()) return;
        String text = Normalizer.normalize(value, Normalizer.Form.NFKC);
        var separators = SEPARATORS.matcher(text);
        int start = 0;
        while (separators.find()) {
            String alias = text.substring(start, separators.start()).strip();
            if (!alias.isEmpty()) consumer.accept(alias);
            start = separators.end();
        }
        String last = text.substring(start).strip();
        if (!last.isEmpty()) consumer.accept(last);
    }
}
