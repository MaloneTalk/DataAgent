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
package io.github.malonetalk.helper.metric;

import static io.github.malonetalk.helper.metric.MetricSqlCompiler.invalid;

import io.github.malonetalk.model.bo.MetricExecutionRequestBo.Filter;
import io.github.malonetalk.model.bo.MetricExecutionRequestBo.Operator;
import io.github.malonetalk.utils.DateTimeUtils;
import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

final class MetricFilterHelper {
    private MetricFilterHelper() {}

    private enum Kind {
        INTEGER(
                "TINYINT,SMALLINT,MEDIUMINT,INTEGER,INT,BIGINT,INT2,INT4,INT8,INT16,INT32,INT64,UINT8,UINT16,UINT32,UINT64"),
        DECIMAL(
                "DECIMAL,NUMERIC,NUMBER,REAL,DOUBLE,DOUBLE"
                        + " PRECISION,FLOAT,FLOAT4,FLOAT8,FLOAT32,FLOAT64"),
        TEXT(
                "CHAR,VARCHAR,VARCHAR2,NCHAR,NVARCHAR,NVARCHAR2,TEXT,TINYTEXT,MEDIUMTEXT,LONGTEXT,BPCHAR,CHARACTER,CHARACTER"
                    + " VARYING,STRING,FIXEDSTRING,ENUM"),
        BOOLEAN("BOOL,BOOLEAN"),
        DATE("DATE,DATE32"),
        DATETIME(
                "DATETIME,DATETIME2,DATETIME64,SMALLDATETIME,TIMESTAMP,TIMESTAMP WITHOUT TIME"
                        + " ZONE");

        private final Set<String> names;

        Kind(String names) {
            this.names = Set.of(names.split(","));
        }
    }

    /** 旧元数据可能没有 BIT 位数，不能把它当作布尔列。先检查宽度，再去掉常规长度和精度。 */
    private static Kind kind(String type, String dialect) {
        String name = Objects.toString(type, "").trim().toUpperCase(Locale.ROOT);
        if (name.equals("TINYINT(1)") || name.equals("BIT(1)")) return Kind.BOOLEAN;
        if (name.equals("BIT")) throw invalid("BIT 字段缺少位数，请重新同步表结构");
        if (name.startsWith("BIT(")) throw invalid("仅支持 BIT(1) 的布尔值过滤");
        String base =
                name.replaceAll("\\(\\d+(?:,\\s*\\d+)?\\)", "").replaceFirst(" UNSIGNED$", "");
        if ("sqlserver".equals(dialect) && base.equals("TIMESTAMP"))
            throw invalid("SQL Server 的 TIMESTAMP 是行版本字段");
        for (var kind : Kind.values()) {
            if (kind.names.contains(base)) return kind;
        }
        throw invalid("字段物理类型未知或不支持，请核对表结构");
    }

    static void requireTimeType(String type, String dialect) {
        Kind kind = kind(type, dialect);
        if (kind != Kind.DATE && kind != Kind.DATETIME)
            throw invalid("指标时间字段须为日期或日期时间类型，不能使用数字或文本时间");
    }

    static String condition(String field, String type, String dialect, Filter filter) {
        var op = filter.operator();
        if (op == null) throw invalid("过滤条件必须指定 operator");
        var value = filter.value();
        if (op == Operator.IS_NULL || op == Operator.IS_NOT_NULL) {
            if (value != null) throw invalid("判空条件不接受 value");
            return field + (op == Operator.IS_NULL ? " IS NULL" : " IS NOT NULL");
        }
        Kind kind = kind(type, dialect);
        if (kind == Kind.BOOLEAN
                && !Set.of(Operator.EQ, Operator.NE, Operator.IN, Operator.NOT_IN).contains(op))
            throw invalid("布尔字段只支持等值、集合和判空条件");
        if (op == Operator.IN || op == Operator.NOT_IN || op == Operator.BETWEEN) {
            if (!(value instanceof List<?> values) || values.isEmpty()) throw invalid("过滤条件需要非空数组");
            if (op == Operator.BETWEEN && values.size() != 2) throw invalid("BETWEEN 需要两个边界值");
            var items = values.stream().map(v -> literal(kind, v)).toList();
            if (op == Operator.BETWEEN) return field + " BETWEEN " + String.join(" AND ", items);
            return field
                    + (op == Operator.IN ? " IN (" : " NOT IN (")
                    + String.join(", ", items)
                    + ")";
        }
        String symbol =
                switch (op) {
                    case EQ -> "=";
                    case NE -> "<>";
                    case GT -> ">";
                    case GTE -> ">=";
                    case LT -> "<";
                    case LTE -> "<=";
                    default -> throw invalid("不支持的过滤操作");
                };
        return field + " " + symbol + " " + literal(kind, value);
    }

    /** 数组逐项应用相同规则，防止布尔或数值与文本比较时触发数据库隐式转换。 */
    private static String literal(Kind kind, Object value) {
        if (kind == Kind.BOOLEAN && value instanceof Boolean flag) return flag.toString();
        if ((kind == Kind.INTEGER || kind == Kind.DECIMAL) && value instanceof Number number) {
            try {
                var decimal = new BigDecimal(number.toString());
                if (kind == Kind.INTEGER && decimal.stripTrailingZeros().scale() > 0)
                    throw invalid("整数字段不能使用小数过滤");
                return decimal.toString();
            } catch (NumberFormatException exception) {
                throw invalid("过滤值必须是有效数字");
            }
        }
        if (!(value instanceof String text)) throw invalid("过滤值与字段类型不匹配");
        try {
            return switch (kind) {
                case DATE -> "'" + DateTimeUtils.parseDate(text) + "'";
                case DATETIME -> {
                    if (text.length() == 10) yield "'" + DateTimeUtils.parseDate(text) + "'";
                    var time = DateTimeUtils.parseDateTime(text);
                    yield "'"
                            + time.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME).replace('T', ' ')
                            + "'";
                }
                case TEXT -> {
                    // 拒绝存在方言转义歧义的反斜杠，单引号只按标准 SQL 字面量转义。
                    if (text.contains("\\") || text.chars().anyMatch(Character::isISOControl))
                        throw invalid("过滤值不支持反斜杠及控制字符");
                    yield "'" + text.replace("'", "''") + "'";
                }
                default -> throw invalid("过滤值与字段类型不匹配，请使用对应的数字或布尔值");
            };
        } catch (DateTimeException exception) {
            throw invalid("日期或日期时间过滤值无效");
        }
    }
}
