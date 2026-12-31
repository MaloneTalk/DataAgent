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

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;

/** 严格解析日期和无时区时间；MySQL 存储限制由专用方法校验，不限制通用解析的年份。 */
public final class DateTimeUtils {
    /** 需要把本地日期时间映射到时间线时使用的默认时区；解析方法本身不应用时区。 */
    public static final ZoneId DEFAULT_ZONE = ZoneId.of("Asia/Shanghai");

    private static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss")
                    .withResolverStyle(ResolverStyle.STRICT);

    private DateTimeUtils() {}

    /**
     * 按 ISO 本地日期格式解析文本，不裁剪首尾空白。
     *
     * @throws DateTimeException 格式错误或日期不存在
     * @throws NullPointerException 文本为 null
     */
    public static LocalDate parseDate(String text) {
        return LocalDate.parse(text);
    }

    /**
     * 解析带 T 分隔符的 ISO 本地日期时间或 uuuu-MM-dd HH:mm:ss 格式，不应用时区或裁剪空白。
     *
     * @throws DateTimeException 格式错误或日期时间不存在
     * @throws NullPointerException 文本为 null
     */
    public static LocalDateTime parseDateTime(String text) {
        return text.indexOf('T') >= 0
                ? LocalDateTime.parse(text)
                : LocalDateTime.parse(text, DATE_TIME);
    }

    /**
     * 按 ISO 本地日期格式解析，并限制年份为 MySQL DATE 支持的 1000–9999；不裁剪空白。
     *
     * @throws DateTimeException 格式错误、日期不存在或年份超出范围
     * @throws NullPointerException 文本为 null
     */
    public static LocalDate parseMysqlDate(String text) {
        LocalDate date = parseDate(text);
        requireMysqlYear(date.getYear());
        return date;
    }

    /**
     * 按 {@link #parseDateTime(String)} 解析，校验 CSV 的 MySQL DATETIME 存储范围和整秒精度。
     *
     * @throws DateTimeException 解析失败、年份不在 1000–9999 或包含非零小数秒
     * @throws NullPointerException 文本为 null
     */
    public static LocalDateTime parseMysqlDateTime(String text) {
        LocalDateTime date = parseDateTime(text);
        requireMysqlYear(date.getYear());
        if (date.getNano() != 0)
            throw new DateTimeException("MySQL date-time must use whole seconds.");
        return date;
    }

    private static void requireMysqlYear(int year) {
        if (year < 1000 || year > 9999)
            throw new DateTimeException("Date is outside the MySQL range.");
    }
}
