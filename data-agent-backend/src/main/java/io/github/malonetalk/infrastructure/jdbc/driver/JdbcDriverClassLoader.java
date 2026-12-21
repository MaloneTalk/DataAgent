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
package io.github.malonetalk.infrastructure.jdbc.driver;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLClassLoader;

/** 驱动隔离类加载器：共享 JDK/日志等 API，其余依赖优先从驱动 jar 加载。 */
public final class JdbcDriverClassLoader extends URLClassLoader {

    private static final String[] PARENT_FIRST_PREFIXES = {
        "java.",
        "javax.",
        "jakarta.",
        "jdk.",
        "sun.",
        "com.sun.",
        "org.slf4j.",
        "ch.qos.logback.",
        "org.w3c.",
        "org.xml."
    };

    JdbcDriverClassLoader(URL[] urls, ClassLoader parent) {
        super(urls, parent);
    }

    @Override
    protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
        if (parentFirst(name)) {
            return super.loadClass(name, resolve);
        }
        synchronized (getClassLoadingLock(name)) {
            Class<?> loaded = findLoadedClass(name);
            if (loaded == null) {
                try {
                    loaded = findClass(name);
                } catch (ClassNotFoundException e) {
                    loaded = super.loadClass(name, false);
                }
            }
            if (resolve) {
                resolveClass(loaded);
            }
            return loaded;
        }
    }

    /** 将清理辅助类定义在当前隔离加载器中，使其调用 DriverManager 时具备驱动类可见性。 */
    Class<?> defineManagerCleanupHelper() {
        String resourceName =
                "io/github/malonetalk/infrastructure/jdbc/driver/JdbcDriverManagerCleanup.class";
        ClassLoader appLoader = JdbcDriverClassLoader.class.getClassLoader();
        try (InputStream input = appLoader.getResourceAsStream(resourceName)) {
            if (input == null) {
                throw new IllegalStateException("Missing JDBC cleanup helper class resource");
            }
            byte[] bytes = input.readAllBytes();
            return defineClass(
                    "io.github.malonetalk.infrastructure.jdbc.driver.JdbcDriverManagerCleanup",
                    bytes,
                    0,
                    bytes.length);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to define JDBC cleanup helper", e);
        }
    }

    private boolean parentFirst(String name) {
        for (String prefix : PARENT_FIRST_PREFIXES) {
            if (name.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }
}
