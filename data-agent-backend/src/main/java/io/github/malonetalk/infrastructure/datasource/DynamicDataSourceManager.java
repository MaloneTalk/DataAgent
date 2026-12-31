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

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.infrastructure.jdbc.driver.JdbcDriverClassLoaderManager;
import io.github.malonetalk.infrastructure.jdbc.driver.JdbcDriverThreadContextWrapper;
import io.github.malonetalk.infrastructure.jdbc.driver.LoadedJdbcDriver;
import io.github.malonetalk.model.bo.BuiltinJdbcDriverBo;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.utils.CredentialEncryptor;
import io.opentelemetry.instrumentation.jdbc.datasource.JdbcTelemetry;
import jakarta.annotation.PreDestroy;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class DynamicDataSourceManager {

    private static final int MAX_POOL_SIZE = 5;
    private static final int MIN_IDLE = 1;
    private static final long IDLE_TIMEOUT = 300000L;
    private static final long CONNECTION_TIMEOUT = 10000L;
    private static final long MAX_LIFETIME = 600000L;

    private final ConcurrentHashMap<Integer, HikariDataSource> dataSourcePool =
            new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Driver> builtinDrivers = new ConcurrentHashMap<>();
    private final JdbcTelemetry jdbcTelemetry;
    private final JdbcDriverClassLoaderManager driverClassLoaders;
    private final CredentialEncryptor encryption;
    private final BuiltinJdbcDriverRegistry builtinRegistry;

    public DataSource getOrCreateDataSource(DatasourcePo datasource) {
        HikariDataSource pool =
                dataSourcePool.computeIfAbsent(
                        datasource.getId(), id -> createDataSource(datasource, false));
        return jdbcTelemetry.wrap(pool);
    }

    public boolean testConnection(DatasourcePo datasource) throws SQLException {
        try (HikariDataSource pool = createDataSource(datasource, true);
                Connection connection = pool.getConnection()) {
            return connection.isValid(5);
        }
    }

    private HikariDataSource createDataSource(DatasourcePo datasource, boolean inspection) {
        DataSourceType type =
                DataSourceType.fromCode(datasource.getType())
                        .orElseThrow(
                                () ->
                                        BusinessErrorBuilder.forType(
                                                        ErrorType.UNSUPPORTED_DATASOURCE_TYPE)
                                                .message(
                                                        "Unsupported datasource type: "
                                                                + datasource.getType())
                                                .toException());

        String jdbcUrl = resolveJdbcUrl(datasource, type);

        // Hikari 初始化连接池时会加载并实例化驱动；将加载失败转译为可操作的业务提示。
        try {
            ResolvedDriver resolved = resolveDriver(datasource, type);
            HikariConfig config =
                    getHikariConfig(
                            datasource,
                            jdbcUrl,
                            type,
                            inspection,
                            resolved.driver(),
                            resolved.classLoader());

            log.info(
                    "Creating datasource pool for [{}] type={}",
                    datasource.getName(),
                    type.getCode());

            return JdbcDriverThreadContextWrapper.call(
                    resolved.classLoader(), () -> new HikariDataSource(config));
        } catch (RuntimeException e) {
            throw translateInitializationFailure(type, e);
        } catch (Error e) {
            throw translateInitializationFailure(type, e);
        }
    }

    /** 在驱动隔离类加载器的线程上下文下执行 JDBC 操作，统一恢复原 TCCL。 */
    public <T> T withDriverClassLoader(
            DatasourcePo datasource, java.util.function.Supplier<T> action) {
        ClassLoader classLoader = driverClassLoader(datasource);
        return JdbcDriverThreadContextWrapper.call(classLoader, action);
    }

    private ClassLoader driverClassLoader(DatasourcePo datasource) {
        Integer driverId = datasource.getDriverId();
        if (driverId != null && driverId > 0) {
            return driverClassLoaders.load(driverId).classLoader();
        }
        return null;
    }

    /** 区分驱动加载失败与连接失败，驱动异常交由全局错误映射处理。 */
    RuntimeException translateInitializationFailure(DataSourceType type, Throwable exception) {
        for (Throwable current = exception; current != null; current = current.getCause()) {
            if (current instanceof ClassNotFoundException
                    || current instanceof NoClassDefFoundError) {
                return BusinessErrorBuilder.forType(ErrorType.JDBC_DRIVER_NOT_FOUND)
                        .message(
                                String.format(
                                        "未找到 JDBC 驱动类（%s 类型）。请先在 JDBC 驱动管理中安装" + "并启用对应驱动。",
                                        type.getCode()))
                        .cause(exception)
                        .toException();
            }
        }
        if (exception instanceof RuntimeException runtimeException) {
            throw runtimeException;
        }
        throw new RuntimeException("Unexpected datasource initialization failure", exception);
    }

    private ResolvedDriver resolveDriver(DatasourcePo datasource, DataSourceType type) {
        Integer driverId = datasource.getDriverId();
        if (driverId != null && driverId > 0) {
            LoadedJdbcDriver loaded = driverClassLoaders.load(driverId);
            return new ResolvedDriver(loaded.driver(), loaded.classLoader());
        }
        Optional<BuiltinJdbcDriverBo> builtin = builtinRegistry.findById(driverId);
        if (builtin.isEmpty() && driverId == null) {
            builtin = builtinRegistry.findByTemplate(type);
        }
        if (builtin.isPresent()) {
            return new ResolvedDriver(builtinDriver(builtin.get()), null);
        }
        throw BusinessErrorBuilder.forType(ErrorType.JDBC_DRIVER_NOT_FOUND)
                .message("该数据源未绑定 JDBC 驱动，请先在 JDBC 驱动管理中安装并选择驱动")
                .toException();
    }

    private Driver builtinDriver(BuiltinJdbcDriverBo builtin) {
        return builtinDrivers.computeIfAbsent(
                builtin.driverClassName(),
                driverClassName -> {
                    try {
                        return (Driver)
                                Class.forName(driverClassName)
                                        .getDeclaredConstructor()
                                        .newInstance();
                    } catch (Throwable e) {
                        throw BusinessErrorBuilder.forType(ErrorType.JDBC_DRIVER_NOT_FOUND)
                                .message("内置 " + builtin.name() + " JDBC 驱动加载失败")
                                .cause(e)
                                .toException();
                    }
                });
    }

    private HikariConfig getHikariConfig(
            DatasourcePo datasource,
            String jdbcUrl,
            DataSourceType type,
            boolean inspection,
            Driver driver,
            ClassLoader driverClassLoader) {
        HikariConfig config = new HikariConfig();
        Properties properties = new Properties();
        if (datasource.getUsername() != null) {
            properties.setProperty("user", datasource.getUsername());
        }
        if (datasource.getPassword() != null) {
            // 库中密码为密文，连接前还原为明文。
            properties.setProperty(
                    "password",
                    encryption.decrypt(
                            datasource.getPassword(), ErrorType.DATASOURCE_PASSWORD_INVALID));
        }
        if (!inspection && type == DataSourceType.MYSQL) {
            // Positive fetchSize alone still buffers the entire result in Connector/J.
            properties.setProperty("useCursorFetch", "true");
            properties.setProperty("useServerPrepStmts", "true");
        }
        if (inspection) {
            // Pool acquisition/isValid timeouts do not bound the driver's initial handshake.
            jdbcUrl = type.inspectionJdbcUrl(jdbcUrl);
            type.getInspectionTimeouts().forEach(properties::setProperty);
        }
        config.setDataSource(
                new DriverConnectionDataSource(driver, jdbcUrl, properties, driverClassLoader));

        config.setMaximumPoolSize(inspection ? 1 : MAX_POOL_SIZE);
        config.setMinimumIdle(MIN_IDLE);
        config.setIdleTimeout(IDLE_TIMEOUT);
        config.setConnectionTimeout(CONNECTION_TIMEOUT);
        config.setMaxLifetime(MAX_LIFETIME);
        config.setPoolName("ds-" + datasource.getId() + "-" + type.getCode());
        return config;
    }

    String resolveJdbcUrl(DatasourcePo datasource, DataSourceType type) {
        String jdbcUrl;
        if (datasource.getConnectionUrl() != null && !datasource.getConnectionUrl().isBlank()) {
            // 库中 connectionUrl 为密文（可能含密码），连接前还原。
            jdbcUrl =
                    encryption.decrypt(
                            datasource.getConnectionUrl(), ErrorType.DATASOURCE_URL_INVALID);
        } else {
            if (type == DataSourceType.CUSTOM || type == DataSourceType.SQLITE) {
                throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                        .message("该数据源模板必须填写 connectionUrl")
                        .toException();
            }
            if (datasource.getHost() == null || datasource.getPort() == null) {
                throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                        .message("请填写主机、端口、数据库名，或直接填写 connectionUrl")
                        .toException();
            }
            jdbcUrl =
                    type.buildJdbcUrl(
                            datasource.getHost(),
                            datasource.getPort(),
                            datasource.getDatabaseName());
        }
        if (type == DataSourceType.POSTGRESQL
                && datasource.getSchemaName() != null
                && !datasource.getSchemaName().isBlank()) {
            jdbcUrl =
                    withQueryParameter(jdbcUrl, "currentSchema", datasource.getSchemaName().trim());
        }
        return jdbcUrl;
    }

    private static String withQueryParameter(String jdbcUrl, String key, String value) {
        String[] parts = jdbcUrl.split("\\?", 2);
        List<String> parameters = new ArrayList<>();
        if (parts.length == 2) {
            for (String parameter : parts[1].split("&")) {
                if (!parameter.isEmpty() && !parameter.split("=", 2)[0].equals(key)) {
                    parameters.add(parameter);
                }
            }
        }
        parameters.add(key + "=" + URLEncoder.encode(value, StandardCharsets.UTF_8));
        return parts[0] + "?" + String.join("&", parameters);
    }

    public void removeDataSource(Integer datasourceId) {
        HikariDataSource ds = dataSourcePool.remove(datasourceId);
        if (ds != null && !ds.isClosed()) {
            ds.close();
            log.info("Closed datasource pool for datasourceId={}", datasourceId);
        }
    }

    @PreDestroy
    public void destroy() {
        log.info("Shutting down all dynamic datasource pools, count={}", dataSourcePool.size());
        dataSourcePool.forEach(
                (id, ds) -> {
                    if (!ds.isClosed()) {
                        ds.close();
                    }
                });
        dataSourcePool.clear();
    }

    private record ResolvedDriver(Driver driver, ClassLoader classLoader) {}
}
