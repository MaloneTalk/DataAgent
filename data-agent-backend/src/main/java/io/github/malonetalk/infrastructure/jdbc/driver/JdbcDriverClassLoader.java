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

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLClassLoader;

/**
 * 驱动隔离类加载器：共享 JDK/日志等 API，其余依赖优先从驱动 jar 加载。
 *
 * <p>这里有意偏离标准双亲委派：驱动 jar 常携带自己兼容版本的 Guava、HTTP Client、ANTLR 等依赖，
 * 若先交给父加载器，会误用应用依赖版本并引发二进制不兼容，或多个驱动同库不同版本冲突。
 * 因此除 JDBC API、JDK 与日志等必须共享的包外，先查找驱动自身 jar，找不到时才回退父加载器。
 */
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
        // JDBC API 与公共日志必须由父加载器提供，保证类型统一；其他类打破双亲委派以保证驱动依赖隔离。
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

    /**
     * 在驱动隔离类加载器中定义清理辅助类。
     *
     * <p>DriverManager 注销驱动时会校验调用方类加载器能否看到驱动类；直接使用应用类加载器中的
     * {@link JdbcDriverManagerCleanup} 会导致校验失败。因此读取同一份 class 字节码，用当前隔离
     * 加载器 {@code defineClass} 定义新的 Class 对象，再通过共享接口 {@link
     * JdbcDriverManagerCleanupAction} 调用，避免反射硬编码方法名。
     * 类名和资源路径都从类本身推导，后续调整包位置时无需同步修改字符串。
     */
    Class<?> defineManagerCleanupHelper() {
        String helperClassName = JdbcDriverManagerCleanup.class.getName();
        String resourceName = helperClassName.replace('.', '/') + ".class";
        ClassLoader appLoader = JdbcDriverManagerCleanup.class.getClassLoader();
        try (InputStream input = appLoader.getResourceAsStream(resourceName)) {
            if (input == null) {
                throw new IllegalStateException("Missing JDBC cleanup helper class resource");
            }
            byte[] bytes = input.readAllBytes();
            return defineClass(helperClassName, bytes, 0, bytes.length);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to define JDBC cleanup helper", e);
        }
    }

    /** 这些包与后端共享，避免同名 API 出现两个 Class 对象或日志实现分裂。 */
    private boolean parentFirst(String name) {
        for (String prefix : PARENT_FIRST_PREFIXES) {
            if (name.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }
}
