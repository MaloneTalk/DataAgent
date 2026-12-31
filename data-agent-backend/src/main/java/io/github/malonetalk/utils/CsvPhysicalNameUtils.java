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

import java.util.regex.Pattern;

/** 统一 CSV 建表、数据写入和孤立表清理使用的物理表名与列名格式。 */
public final class CsvPhysicalNameUtils {
    private static final String TABLE_PREFIX = "csv_t_";
    private static final Pattern IDENTIFIER = Pattern.compile("[a-f0-9]{32}");
    private static final Pattern TABLE = Pattern.compile(TABLE_PREFIX + IDENTIFIER.pattern());

    private CsvPhysicalNameUtils() {}

    /**
     * 为 32 位小写十六进制标识添加 CSV 表名前缀；不自动裁剪或转换大小写。
     *
     * @throws IllegalArgumentException 标识格式不符合要求
     * @throws NullPointerException 标识为 null
     */
    public static String table(String identifier) {
        if (!IDENTIFIER.matcher(identifier).matches())
            throw new IllegalArgumentException("Invalid CSV table identifier.");
        return TABLE_PREFIX + identifier;
    }

    /**
     * 判断表名是否完整匹配 CSV 托管表格式，用于限定清理范围。
     *
     * @throws NullPointerException 表名为 null
     */
    public static boolean isManagedTable(String name) {
        return TABLE.matcher(name).matches();
    }

    /** 将从零开始的列序号映射为 c001、c002 等名称；调用方负责保证序号非负。 */
    public static String column(int index) {
        return "c%03d".formatted(index + 1);
    }
}
