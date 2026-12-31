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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.properties.JdbcDriverProperties;
import io.github.malonetalk.utils.CredentialEncryptor;
import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.instrumentation.jdbc.datasource.JdbcTelemetry;
import java.net.ServerSocket;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** 池初始化失败的转译逻辑：缺驱动必须给出可操作的业务提示，而不是裸 INTERNAL_ERROR。 */
class DynamicDataSourceManagerTest {

    private final CredentialEncryptor encryption = mock(CredentialEncryptor.class);

    private final DynamicDataSourceManager manager =
            new DynamicDataSourceManager(
                    JdbcTelemetry.create(OpenTelemetry.noop()),
                    null,
                    encryption,
                    new BuiltinJdbcDriverRegistry(mysqlProperties()));

    {
        // 这里只关心连接池与 URL 拼接逻辑，加解密由 CredentialEncryptorTest 覆盖；幂等透传。
        when(encryption.decrypt(any(), any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private static JdbcDriverProperties mysqlProperties() {
        JdbcDriverProperties properties = new JdbcDriverProperties();
        JdbcDriverProperties.BuiltinDriver mysql = new JdbcDriverProperties.BuiltinDriver();
        mysql.setId(-1);
        mysql.setName("MySQL");
        mysql.setDriverClassName("com.mysql.cj.jdbc.Driver");
        mysql.setGroupId("com.mysql");
        mysql.setArtifactId("mysql-connector-j");
        mysql.setVersion("9.6.0");
        properties.setBuiltins(java.util.List.of(mysql));
        return properties;
    }

    @Test
    void missingDriverYieldsActionableBusinessException() {
        DatasourcePo ds = new DatasourcePo();
        ds.setId(1);
        ds.setName("pg-without-driver");
        ds.setType("postgresql");
        ds.setHost("localhost");
        ds.setPort(5432);
        ds.setDatabaseName("db");

        BusinessException ex =
                assertThrows(BusinessException.class, () -> manager.getOrCreateDataSource(ds));

        assertEquals(ErrorCode.JDBC_DRIVER_NOT_FOUND, ex.getErrorCode());
        assertTrue(ex.getMessage().contains("JDBC 驱动管理"));
    }

    @Test
    @Timeout(20)
    void stalledMysqlHandshakeTimesOutAndClosesSocket() throws Exception {
        try (var server = new ServerSocket(0)) {
            server.setSoTimeout(15000);
            var disconnected =
                    CompletableFuture.supplyAsync(
                            () -> {
                                try (var socket = server.accept()) {
                                    socket.setSoTimeout(15000);
                                    // Accept TCP but never send a MySQL greeting.
                                    return socket.getInputStream().read();
                                } catch (Exception e) {
                                    throw new RuntimeException(e);
                                }
                            });
            var ds = new DatasourcePo();
            ds.setType("mysql");
            ds.setName("stalled-handshake");
            ds.setConnectionUrl(
                    "jdbc:mysql://127.0.0.1:"
                            + server.getLocalPort()
                            + "/test?connectTimeout=0&socketTimeout=0");
            long start = System.nanoTime();
            assertThrows(RuntimeException.class, () -> manager.testConnection(ds));
            assertTrue(TimeUnit.NANOSECONDS.toSeconds(System.nanoTime() - start) < 12);
            assertEquals(-1, disconnected.get(2, TimeUnit.SECONDS));
        }
    }

    @Test
    void postgresSchemaIsMergedIntoJdbcUrl() {
        DatasourcePo ds = new DatasourcePo();
        ds.setType("postgresql");
        ds.setHost("localhost");
        ds.setPort(5432);
        ds.setDatabaseName("demo");
        ds.setSchemaName("analytics");

        assertEquals(
                "jdbc:postgresql://localhost:5432/demo?currentSchema=analytics",
                manager.resolveJdbcUrl(ds, DataSourceType.POSTGRESQL));

        ds.setConnectionUrl("jdbc:postgresql://localhost:5432/demo?ssl=true&currentSchema=old");
        assertEquals(
                "jdbc:postgresql://localhost:5432/demo?ssl=true&currentSchema=analytics",
                manager.resolveJdbcUrl(ds, DataSourceType.POSTGRESQL));

        ds.setSchemaName(" ");
        assertEquals(
                "jdbc:postgresql://localhost:5432/demo?ssl=true&currentSchema=old",
                manager.resolveJdbcUrl(ds, DataSourceType.POSTGRESQL));
    }
}
