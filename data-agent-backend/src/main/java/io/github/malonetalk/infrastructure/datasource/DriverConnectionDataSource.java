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

import java.io.PrintWriter;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.util.Properties;
import java.util.logging.Logger;
import javax.sql.DataSource;

/** 将运行时加载的 Driver 实例适配为 Hikari 可用的 DataSource，不依赖 DriverManager。 */
final class DriverConnectionDataSource implements DataSource {

    private final Driver driver;
    private final String jdbcUrl;
    private final Properties properties;
    private final ClassLoader driverClassLoader;

    DriverConnectionDataSource(
            Driver driver, String jdbcUrl, Properties properties, ClassLoader driverClassLoader) {
        this.driver = driver;
        this.jdbcUrl = jdbcUrl;
        this.properties = new Properties();
        if (properties != null) {
            this.properties.putAll(properties);
        }
        this.driverClassLoader = driverClassLoader;
    }

    @Override
    public Connection getConnection() throws SQLException {
        return connect(copyProperties(properties));
    }

    @Override
    public Connection getConnection(String username, String password) throws SQLException {
        Properties props = copyProperties(properties);
        if (username != null) {
            props.setProperty("user", username);
        }
        if (password != null) {
            props.setProperty("password", password);
        }
        return connect(props);
    }

    private Connection connect(Properties props) throws SQLException {
        Thread thread = Thread.currentThread();
        ClassLoader previous = thread.getContextClassLoader();
        if (driverClassLoader != null) {
            thread.setContextClassLoader(driverClassLoader);
        }
        try {
            return driver.connect(jdbcUrl, props);
        } finally {
            if (driverClassLoader != null) {
                thread.setContextClassLoader(previous);
            }
        }
    }

    private Properties copyProperties(Properties source) {
        Properties copy = new Properties();
        copy.putAll(source);
        return copy;
    }

    @Override
    public PrintWriter getLogWriter() {
        return null;
    }

    @Override
    public void setLogWriter(PrintWriter out) {}

    @Override
    public void setLoginTimeout(int seconds) {}

    @Override
    public int getLoginTimeout() {
        return 0;
    }

    @Override
    public Logger getParentLogger() throws SQLFeatureNotSupportedException {
        throw new SQLFeatureNotSupportedException();
    }

    @Override
    public <T> T unwrap(Class<T> iface) throws SQLException {
        if (iface.isInstance(this)) {
            return iface.cast(this);
        }
        throw new SQLException("Not a wrapper for " + iface.getName());
    }

    @Override
    public boolean isWrapperFor(Class<?> iface) {
        return iface.isInstance(this);
    }
}
