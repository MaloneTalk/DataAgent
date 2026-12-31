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
package io.github.malonetalk.infrastructure.jdbc.driver;

import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import java.io.IOException;
import java.net.URL;
import java.sql.Driver;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** 按驱动 ID 缓存隔离类加载器和 Driver 实例，删除驱动时释放。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JdbcDriverClassLoaderManager {

    private final JdbcDriverArtifactStore store;
    private final Map<Integer, LoadedJdbcDriver> loaded = new ConcurrentHashMap<>();

    public LoadedJdbcDriver load(Integer driverId) {
        return loaded.computeIfAbsent(driverId, this::doLoad);
    }

    public void close(Integer driverId) {
        LoadedJdbcDriver driver = loaded.remove(driverId);
        if (driver != null) {
            deregisterManagedDrivers(driverId, driver.classLoader());
            closeQuietly(driver.classLoader());
        }
    }

    private LoadedJdbcDriver doLoad(Integer driverId) {
        JdbcDriverDescriptor descriptor =
                store.readDescriptor(driverId)
                        .orElseThrow(
                                () ->
                                        BusinessErrorBuilder.forType(
                                                        ErrorType.JDBC_DRIVER_NOT_FOUND)
                                                .message("JDBC 驱动文件不存在，请重新安装驱动")
                                                .toException());
        List<String> jars = descriptor.jars();
        if (jars == null || jars.isEmpty()) {
            throw BusinessErrorBuilder.forType(ErrorType.JDBC_DRIVER_NOT_FOUND)
                    .message("JDBC 驱动缺少 jar 文件")
                    .toException();
        }
        java.nio.file.Path lib = store.driverDirectory(driverId).resolve("lib");
        URL[] urls =
                jars.stream()
                        .map(name -> lib.resolve(name).toUri())
                        .map(
                                uri -> {
                                    try {
                                        return uri.toURL();
                                    } catch (IOException e) {
                                        throw new IllegalStateException(e);
                                    }
                                })
                        .toArray(URL[]::new);
        JdbcDriverClassLoader classLoader =
                new JdbcDriverClassLoader(
                        urls, JdbcDriverClassLoaderManager.class.getClassLoader());
        try {
            Driver driver =
                    JdbcDriverThreadContextWrapper.call(
                            classLoader,
                            () -> {
                                try {
                                    Class<?> type =
                                            Class.forName(
                                                    descriptor.driverClassName(),
                                                    true,
                                                    classLoader);
                                    if (!Driver.class.isAssignableFrom(type)) {
                                        throw new ClassCastException(
                                                "Not a java.sql.Driver: "
                                                        + descriptor.driverClassName());
                                    }
                                    return (Driver) type.getDeclaredConstructor().newInstance();
                                } catch (ReflectiveOperationException e) {
                                    throw new DriverLoadFailure(e);
                                }
                            });
            log.info(
                    "Loaded JDBC driver: driverId={}, driverClass={}",
                    driverId,
                    descriptor.driverClassName());
            return new LoadedJdbcDriver(descriptor.driverClassName(), driver, classLoader);
        } catch (Throwable e) {
            deregisterManagedDrivers(driverId, classLoader);
            closeQuietly(classLoader);
            Throwable cause = e instanceof DriverLoadFailure failure ? failure.getCause() : e;
            throw BusinessErrorBuilder.forType(ErrorType.JDBC_DRIVER_LOAD_FAILED)
                    .message("加载 JDBC 驱动类失败：" + descriptor.driverClassName())
                    .cause(cause)
                    .toException();
        }
    }

    private void deregisterManagedDrivers(Integer driverId, JdbcDriverClassLoader classLoader) {
        try {
            Class<?> helperClass = classLoader.defineManagerCleanupHelper();
            JdbcDriverManagerCleanupAction cleanup =
                    (JdbcDriverManagerCleanupAction)
                            helperClass.getDeclaredConstructor().newInstance();
            cleanup.deregisterManagedDrivers();
        } catch (Throwable e) {
            log.warn(
                    "Failed to deregister JDBC driver from DriverManager: driverId={}",
                    driverId,
                    e);
        }
    }

    private void closeQuietly(JdbcDriverClassLoader classLoader) {
        try {
            classLoader.close();
        } catch (IOException ignored) {
            // 关闭失败不影响原始加载错误。
        }
    }

    private static final class DriverLoadFailure extends RuntimeException {
        private DriverLoadFailure(Throwable cause) {
            super(cause);
        }
    }
}
