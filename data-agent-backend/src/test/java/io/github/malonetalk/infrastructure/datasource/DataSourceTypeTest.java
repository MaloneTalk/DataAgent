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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Arrays;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class DataSourceTypeTest {
    @Test
    void postgresInspectionReplacesConflictingTimeouts() {
        String url =
                DataSourceType.POSTGRESQL.inspectionJdbcUrl(
                        "jdbc:postgresql://localhost/db?connectTimeout=0&socketTimeout=600&socketTimeout=0&loginTimeout=0");
        // No merge function: duplicate timeout keys must fail this assertion too.
        Map<String, String> query =
                Arrays.stream(url.split("\\?", 2)[1].split("&"))
                        .map(parameter -> parameter.split("=", 2))
                        .collect(Collectors.toMap(pair -> pair[0], pair -> pair[1]));
        assertEquals(
                Map.of("connectTimeout", "5", "socketTimeout", "5", "loginTimeout", "10"), query);
    }

    @Test
    void templatesProvideUrlQuoteAndProbeBehavior() {
        assertEquals(
                "jdbc:mysql://localhost:3306/demo",
                DataSourceType.MYSQL.buildJdbcUrl("localhost", 3306, "demo"));
        assertEquals(
                "jdbc:oracle:thin:@localhost:1521:demo",
                DataSourceType.ORACLE.buildJdbcUrl("localhost", 1521, "demo"));
        assertEquals("`", DataSourceType.MYSQL.identifierQuote());
        assertEquals("\"", DataSourceType.POSTGRESQL.identifierQuote());
        assertEquals("\"", DataSourceType.CUSTOM.identifierQuote());
        assertEquals("SELECT 1 FROM DUAL", DataSourceType.ORACLE.terminationProbeSql());
        assertEquals("SELECT 1", DataSourceType.CUSTOM.terminationProbeSql());
        assertThrows(
                IllegalArgumentException.class,
                () -> DataSourceType.CUSTOM.buildJdbcUrl("localhost", 3306, "demo"));
    }

    @Test
    void recognizesTemplateFromDriverClassNameAndDefaultsToCustom() {
        assertEquals(
                DataSourceType.MYSQL,
                DataSourceType.fromDriverClassName("com.mysql.cj.jdbc.Driver"));
        assertEquals(
                DataSourceType.POSTGRESQL,
                DataSourceType.fromDriverClassName("org.postgresql.Driver"));
        assertEquals(
                DataSourceType.ORACLE,
                DataSourceType.fromDriverClassName("oracle.jdbc.OracleDriver"));
        assertEquals(
                DataSourceType.CLICKHOUSE,
                DataSourceType.fromDriverClassName("com.clickhouse.jdbc.ClickHouseDriver"));
        assertEquals(
                DataSourceType.SQLSERVER,
                DataSourceType.fromDriverClassName("com.microsoft.sqlserver.jdbc.SQLServerDriver"));
        assertEquals(
                DataSourceType.DAMENG,
                DataSourceType.fromDriverClassName("dm.jdbc.driver.DmDriver"));
        assertEquals(
                DataSourceType.OCEANBASE,
                DataSourceType.fromDriverClassName("com.oceanbase.jdbc.Driver"));
        assertEquals(DataSourceType.SQLITE, DataSourceType.fromDriverClassName("org.sqlite.JDBC"));
        assertEquals(
                DataSourceType.CUSTOM,
                DataSourceType.fromDriverClassName("com.example.OtherDriver"));
        assertEquals(DataSourceType.CUSTOM, DataSourceType.fromDriverClassName(null));
    }
}
