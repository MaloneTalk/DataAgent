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
package io.github.malonetalk.enums;

import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/** 共享 JDBC 物理类型识别，过滤条件不能依赖数据库在文本和数字之间做隐式转换。 */
public enum SqlColumnType {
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

    SqlColumnType(String names) {
        this.names = Set.of(names.split(","));
    }

    /** 保留特殊布尔列的宽度语义，其余类型去掉长度、精度和 UNSIGNED 后缀。 */
    public static String baseName(String type) {
        String name = Objects.toString(type, "").trim().toUpperCase(Locale.ROOT);
        if (name.equals("TINYINT(1)") || name.equals("BIT(1)")) return "BOOLEAN";
        if (name.startsWith("BIT")) return name;
        return name.replaceAll("\\(\\d+(?:,\\s*\\d+)?\\)", "").replaceFirst(" UNSIGNED$", "");
    }

    public static Optional<SqlColumnType> findByBaseName(String base) {
        for (var kind : values()) if (kind.names.contains(base)) return Optional.of(kind);
        return Optional.empty();
    }
}
