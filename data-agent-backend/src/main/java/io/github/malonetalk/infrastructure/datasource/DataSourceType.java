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
package io.github.malonetalk.infrastructure.datasource;

import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.StringJoiner;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum DataSourceType {
    MYSQL(
            "mysql",
            "MySQL",
            "jdbc:mysql://",
            Map.of("connectTimeout", "5000", "socketTimeout", "5000")),
    POSTGRESQL(
            "postgresql",
            "PostgreSQL",
            "jdbc:postgresql://",
            Map.of("connectTimeout", "5", "socketTimeout", "5", "loginTimeout", "10")),
    ORACLE(
            "oracle",
            "Oracle",
            "jdbc:oracle:thin:@",
            Map.of("oracle.net.CONNECT_TIMEOUT", "5000", "oracle.jdbc.ReadTimeout", "5000")),
    CLICKHOUSE(
            "clickhouse",
            "ClickHouse",
            "jdbc:clickhouse://",
            Map.of("connection_timeout", "5000", "socket_timeout", "5000")),
    SQLSERVER(
            "sqlserver",
            "SQL Server",
            "jdbc:sqlserver://",
            Map.of("loginTimeout", "5", "socketTimeout", "5000")),
    DAMENG(
            "dameng",
            "达梦 DM",
            "jdbc:dm://",
            Map.of("connectTimeout", "5000", "socketTimeout", "5000")),
    OCEANBASE(
            "oceanbase",
            "OceanBase",
            "jdbc:oceanbase://",
            Map.of("connectTimeout", "5000", "socketTimeout", "5000")),
    SQLITE("sqlite", "SQLite", "jdbc:sqlite:", Map.of("busy_timeout", "5000")),
    CUSTOM("custom", "自定义", "", Map.of());

    private final String code;
    private final String displayName;
    private final String urlPrefix;

    /** Driver-specific units: PostgreSQL/login timeouts use seconds, others milliseconds. */
    private final Map<String, String> inspectionTimeouts;

    /** 根据 JDBC 驱动类名识别内置连接模板，未识别的驱动归为自定义模板。 */
    public static DataSourceType fromDriverClassName(String driverClassName) {
        if (driverClassName == null || driverClassName.isBlank()) {
            return CUSTOM;
        }
        return switch (driverClassName.trim()) {
            case "com.mysql.cj.jdbc.Driver", "com.mysql.jdbc.Driver" -> MYSQL;
            case "org.postgresql.Driver" -> POSTGRESQL;
            case "oracle.jdbc.OracleDriver", "oracle.jdbc.driver.OracleDriver" -> ORACLE;
            case "com.clickhouse.jdbc.ClickHouseDriver" -> CLICKHOUSE;
            case "com.microsoft.sqlserver.jdbc.SQLServerDriver" -> SQLSERVER;
            case "dm.jdbc.driver.DmDriver" -> DAMENG;
            case "com.oceanbase.jdbc.Driver", "com.alipay.oceanbase.jdbc.Driver" -> OCEANBASE;
            case "org.sqlite.JDBC" -> SQLITE;
            default -> CUSTOM;
        };
    }

    public static Optional<DataSourceType> fromCode(String code) {
        if (code == null) {
            return Optional.empty();
        }
        return Arrays.stream(values())
                .filter(t -> t.code.equalsIgnoreCase(code.trim()))
                .findFirst();
    }

    String inspectionJdbcUrl(String jdbcUrl) {
        if (this != POSTGRESQL) return jdbcUrl;
        // PostgreSQL 的 URL 参数优先于 Properties；只改临时测试 URL，保留其他参数原文。
        String[] parts = jdbcUrl.split("\\?", 2);
        Map<String, String> timeouts = getInspectionTimeouts();
        StringJoiner query = new StringJoiner("&");
        if (parts.length == 2) {
            for (String parameter : parts[1].split("&")) {
                String key = parameter.split("=", 2)[0];
                if (!parameter.isEmpty() && !timeouts.containsKey(key)) query.add(parameter);
            }
        }
        timeouts.forEach((key, value) -> query.add(key + "=" + value));
        return parts[0] + "?" + query;
    }

    public String buildJdbcUrl(String host, int port, String databaseName) {
        return switch (this) {
            case MYSQL, POSTGRESQL, CLICKHOUSE, DAMENG, OCEANBASE ->
                    String.format("%s%s:%d/%s", urlPrefix, host, port, databaseName);
            case ORACLE -> String.format("%s%s:%d:%s", urlPrefix, host, port, databaseName);
            case SQLSERVER ->
                    String.format("%s%s:%d;databaseName=%s", urlPrefix, host, port, databaseName);
            case SQLITE, CUSTOM ->
                    throw new IllegalArgumentException("该数据源模板不支持自动拼接 JDBC URL，请填写 connectionUrl");
        };
    }

    /** 该模板生成 SQL 标识符时使用的引号；自定义模板默认使用双引号。 */
    public String identifierQuote() {
        return switch (this) {
            case MYSQL, OCEANBASE, CLICKHOUSE -> "`";
            default -> "\"";
        };
    }

    /** 查询取消后的连接终止探测 SQL。 */
    public String terminationProbeSql() {
        return this == ORACLE ? "SELECT 1 FROM DUAL" : "SELECT 1";
    }
}
