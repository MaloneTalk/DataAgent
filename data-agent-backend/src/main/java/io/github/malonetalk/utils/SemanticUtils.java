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

import io.github.malonetalk.common.Constants;
import io.github.malonetalk.common.SemanticConstants;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import java.util.Locale;

/** 复用语义元数据的边界校验、名称归一化及大小写无关文本匹配规则。 */
public final class SemanticUtils {

    private SemanticUtils() {}

    /** 要求已提供数据源 ID；null 抛出 BAD_REQUEST，不校验取值范围或数据源是否存在。 */
    public static void requireDatasourceId(Integer datasourceId) {
        RequestAssertUtils.requireNonNull(datasourceId, "datasourceId cannot be null.");
    }

    /**
     * 解析大小写无关的 asc/desc 排序方向；null 默认升序，其他值抛出 BAD_REQUEST。
     * 不裁剪首尾空白，仅 desc 返回 true。
     */
    public static boolean isDescendingSort(String sortOrder) {
        if (sortOrder == null) {
            return false;
        }
        if (Constants.SORT_ORDER_ASC.equalsIgnoreCase(sortOrder)) {
            return false;
        }
        if (Constants.SORT_ORDER_DESC.equalsIgnoreCase(sortOrder)) {
            return true;
        }
        throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                .message("sortOrder must be 'asc' or 'desc', but got: " + sortOrder)
                .toException();
    }

    /** 将 null 或纯空白文本统一为 null，其他文本返回 trim 后的内容。 */
    public static String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    /** 返回必填文本 trim 后的内容；null 或纯空白时以指定提示抛出 BAD_REQUEST。 */
    public static String requireTrimmed(String value, String missingMessage) {
        return RequestAssertUtils.requireNotBlank(value, missingMessage);
    }

    /** 按参数顺序选取首个非空白文本并 trim；数组为 null 或没有有效文本时返回 null。 */
    public static String firstNonBlank(String... values) {
        if (values == null) {
            return null;
        }
        for (String value : values) {
            String normalized = trimToNull(value);
            if (normalized != null) {
                return normalized;
            }
        }
        return null;
    }

    /** 裁剪领域名称并转为小写；null 或纯空白时使用默认领域。 */
    public static String normalizeDomain(String domain) {
        String normalized = trimToNull(domain);
        return normalized == null
                ? SemanticConstants.DEFAULT_DOMAIN
                : normalized.toLowerCase(Locale.ROOT);
    }

    /**
     * 移除标识符中所有反引号和双引号后转为小写，保留限定符和首尾空白。
     *
     * @throws NullPointerException 名称为 null
     */
    public static String normalizeIdentifier(String name) {
        return name.replace("`", "").replace("\"", "").toLowerCase(Locale.ROOT);
    }

    /** 裁剪必填对象名称并转为小写；null 或纯空白时以指定提示抛出 BAD_REQUEST。 */
    public static String normalizeObjectName(String value, String missingMessage) {
        return requireTrimmed(value, missingMessage).toLowerCase(Locale.ROOT);
    }

    /** 裁剪文本和关键字后执行大小写无关的包含匹配；任一参数为 null 或纯空白时返回 false。 */
    public static boolean containsIgnoreCase(String value, String keyword) {
        String normalizedValue = trimToNull(value);
        String normalizedKeyword = trimToNull(keyword);
        return normalizedValue != null
                && normalizedKeyword != null
                && normalizedValue
                        .toLowerCase(Locale.ROOT)
                        .contains(normalizedKeyword.toLowerCase(Locale.ROOT));
    }
}
