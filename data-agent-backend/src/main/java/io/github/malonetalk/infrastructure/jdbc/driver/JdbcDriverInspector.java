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
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Driver;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import lombok.extern.slf4j.Slf4j;
import org.springframework.asm.ClassReader;
import org.springframework.asm.ClassVisitor;
import org.springframework.asm.Opcodes;
import org.springframework.stereotype.Component;

/** 扫描驱动目录中的 jar，定位 java.sql.Driver 实现类。 */
@Slf4j
@Component
public class JdbcDriverInspector {

    private static final String SERVICE_RESOURCE = "META-INF/services/java.sql.Driver";

    public List<String> inspect(Path libDirectory) {
        List<Path> jars = jarFiles(libDirectory);
        if (jars.isEmpty()) {
            return List.of();
        }
        Set<String> candidates = new TreeSet<>();
        for (Path jar : jars) {
            candidates.addAll(readServiceDeclarations(jar));
        }
        if (candidates.isEmpty()) {
            candidates.addAll(scanDriverImplementations(jars));
        }
        List<String> valid = new ArrayList<>();
        try (URLClassLoader loader =
                new URLClassLoader(
                        jars.stream().map(this::toUrl).toArray(URL[]::new),
                        ClassLoader.getPlatformClassLoader())) {
            for (String candidate : candidates) {
                try {
                    Class<?> type = Class.forName(candidate, false, loader);
                    if (Driver.class.isAssignableFrom(type)) {
                        valid.add(candidate);
                    }
                } catch (Throwable ignored) {
                    // 某候选类加载失败只跳过该类，不影响其他候选。
                }
            }
        } catch (IOException e) {
            log.debug("Failed to close JDBC driver inspection classloader", e);
        }
        return valid;
    }

    private List<Path> jarFiles(Path libDirectory) {
        if (libDirectory == null || !Files.isDirectory(libDirectory)) {
            return List.of();
        }
        try (var stream = Files.list(libDirectory)) {
            return stream.filter(path -> path.getFileName().toString().endsWith(".jar"))
                    .sorted()
                    .toList();
        } catch (IOException e) {
            log.warn("Failed to list JDBC driver jars: directory={}", libDirectory);
            return List.of();
        }
    }

    private Set<String> readServiceDeclarations(Path jar) {
        Set<String> result = new TreeSet<>();
        try (JarFile jarFile = new JarFile(jar.toFile())) {
            JarEntry entry = jarFile.getJarEntry(SERVICE_RESOURCE);
            if (entry == null) {
                return result;
            }
            try (var input = jarFile.getInputStream(entry)) {
                String content = new String(input.readAllBytes(), StandardCharsets.UTF_8);
                for (String line : content.split("\\R")) {
                    String trimmed = line.replaceAll("#.*", "").trim();
                    if (!trimmed.isEmpty()) {
                        result.add(trimmed);
                    }
                }
            }
        } catch (IOException e) {
            log.debug("Failed to read JDBC service declaration: jar={}", jar.getFileName());
        }
        return result;
    }

    private Set<String> scanDriverImplementations(List<Path> jars) {
        Map<String, ClassInfo> classes = new HashMap<>();
        for (Path jar : jars) {
            try (JarFile jarFile = new JarFile(jar.toFile())) {
                var entries = jarFile.entries();
                while (entries.hasMoreElements()) {
                    JarEntry entry = entries.nextElement();
                    String name = entry.getName();
                    if (!name.endsWith(".class")
                            || name.startsWith("META-INF/")
                            || name.equals("module-info.class")
                            || name.endsWith("/package-info.class")) {
                        continue;
                    }
                    try (var input = jarFile.getInputStream(entry)) {
                        new ClassReader(input.readAllBytes())
                                .accept(
                                        new ClassVisitor(Opcodes.ASM9) {
                                            @Override
                                            public void visit(
                                                    int version,
                                                    int access,
                                                    String className,
                                                    String signature,
                                                    String superName,
                                                    String[] interfaces) {
                                                classes.put(
                                                        className.replace('/', '.'),
                                                        new ClassInfo(
                                                                className.replace('/', '.'),
                                                                superName == null
                                                                        ? null
                                                                        : superName.replace(
                                                                                '/', '.'),
                                                                interfaces == null
                                                                        ? List.of()
                                                                        : java.util.Arrays.stream(
                                                                                        interfaces)
                                                                                .map(
                                                                                        i ->
                                                                                                i
                                                                                                        .replace(
                                                                                                                '/',
                                                                                                                '.'))
                                                                                .toList(),
                                                                access));
                                            }
                                        },
                                        ClassReader.SKIP_CODE
                                                | ClassReader.SKIP_DEBUG
                                                | ClassReader.SKIP_FRAMES);
                    } catch (RuntimeException | IOException ignored) {
                        // 非法 class 只跳过，不影响其他类扫描。
                    }
                }
            } catch (IOException e) {
                log.debug("Failed to scan JDBC jar: jar={}", jar.getFileName());
            }
        }
        Set<String> result = new TreeSet<>();
        for (ClassInfo info : classes.values()) {
            if ((info.access() & (Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT)) != 0) {
                continue;
            }
            if (implementsDriver(info, classes, new HashSet<>())) {
                result.add(info.name());
            }
        }
        return result;
    }

    private boolean implementsDriver(
            ClassInfo info, Map<String, ClassInfo> classes, Set<String> visited) {
        if (info == null || !visited.add(info.name())) {
            return false;
        }
        if (info.interfaces().contains("java.sql.Driver")) {
            return true;
        }
        for (String parent : info.interfaces()) {
            if (implementsDriver(classes.get(parent), classes, visited)) {
                return true;
            }
        }
        return implementsDriver(classes.get(info.superName()), classes, visited);
    }

    private URL toUrl(Path path) {
        try {
            return path.toUri().toURL();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private record ClassInfo(String name, String superName, List<String> interfaces, int access) {}
}
