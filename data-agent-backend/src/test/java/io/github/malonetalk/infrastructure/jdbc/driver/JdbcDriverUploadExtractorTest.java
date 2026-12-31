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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.properties.JdbcDriverProperties;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JdbcDriverUploadExtractorTest {

    private final JdbcDriverUploadExtractor extractor =
            new JdbcDriverUploadExtractor(new JdbcDriverProperties());

    @Test
    void extractsSingleJarWithChecksum(@TempDir Path tempDir) throws Exception {
        Path source = tempDir.resolve("custom-driver.jar");
        JdbcDriverTestSupport.writeJar(
                source,
                Map.of(
                        JdbcDriverTestSupport.classNameEntry(FakeJdbcDriver.class),
                        JdbcDriverTestSupport.classBytes(FakeJdbcDriver.class)));
        Path lib = tempDir.resolve("lib");
        Files.createDirectories(lib);

        var artifacts = extractor.extract(source, "custom-driver.jar", lib);

        assertEquals(1, artifacts.size());
        assertEquals("custom-driver.jar", artifacts.get(0).fileName());
        assertTrue(Files.isRegularFile(lib.resolve("custom-driver.jar")));
        assertTrue(artifacts.get(0).sha256() != null && !artifacts.get(0).sha256().isBlank());
    }

    @Test
    void extractsJarsFromZipBundle(@TempDir Path tempDir) throws Exception {
        Path jarEntry = tempDir.resolve("inside.jar");
        JdbcDriverTestSupport.writeJar(
                jarEntry,
                Map.of(
                        JdbcDriverTestSupport.classNameEntry(FakeJdbcDriver.class),
                        JdbcDriverTestSupport.classBytes(FakeJdbcDriver.class)));
        Path bundle = tempDir.resolve("bundle.zip");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(bundle))) {
            zip.putNextEntry(new ZipEntry("lib/driver-one.jar"));
            zip.write(Files.readAllBytes(jarEntry));
            zip.closeEntry();
        }
        Path lib = tempDir.resolve("lib");
        Files.createDirectories(lib);

        var artifacts = extractor.extract(bundle, "bundle.zip", lib);

        assertEquals(1, artifacts.size());
        assertEquals("driver-one.jar", artifacts.get(0).fileName());
        assertTrue(Files.isRegularFile(lib.resolve("driver-one.jar")));
    }

    @Test
    void rejectsZipExceedingConfiguredJarLimit(@TempDir Path tempDir) throws Exception {
        Path jarEntry = tempDir.resolve("inside.jar");
        JdbcDriverTestSupport.writeJar(
                jarEntry,
                Map.of(
                        JdbcDriverTestSupport.classNameEntry(FakeJdbcDriver.class),
                        JdbcDriverTestSupport.classBytes(FakeJdbcDriver.class)));
        Path bundle = tempDir.resolve("bundle.zip");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(bundle))) {
            for (String name : new String[] {"lib/driver-one.jar", "lib/driver-two.jar"}) {
                zip.putNextEntry(new ZipEntry(name));
                zip.write(Files.readAllBytes(jarEntry));
                zip.closeEntry();
            }
        }
        JdbcDriverProperties properties = new JdbcDriverProperties();
        properties.getUpload().setMaxJars(1);
        JdbcDriverUploadExtractor limited = new JdbcDriverUploadExtractor(properties);
        Path lib = tempDir.resolve("lib");
        Files.createDirectories(lib);

        BusinessException ex =
                assertThrows(
                        BusinessException.class, () -> limited.extract(bundle, "bundle.zip", lib));
        assertEquals(ErrorCode.JDBC_DRIVER_INVALID, ex.getErrorCode());
    }

    @Test
    void rejectsUnsupportedExtension(@TempDir Path tempDir) throws Exception {
        Path source = tempDir.resolve("driver.txt");
        Files.writeString(source, "not a driver");
        Path lib = tempDir.resolve("lib");
        Files.createDirectories(lib);

        BusinessException ex =
                assertThrows(
                        BusinessException.class,
                        () -> extractor.extract(source, "driver.txt", lib));
        assertEquals(ErrorCode.JDBC_DRIVER_INVALID, ex.getErrorCode());
    }

    @Test
    void rejectsZipWithoutJars(@TempDir Path tempDir) throws Exception {
        Path bundle = tempDir.resolve("empty.zip");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(bundle))) {
            zip.putNextEntry(new ZipEntry("readme.txt"));
            zip.write("hello".getBytes());
            zip.closeEntry();
        }
        Path lib = tempDir.resolve("lib");
        Files.createDirectories(lib);

        BusinessException ex =
                assertThrows(
                        BusinessException.class, () -> extractor.extract(bundle, "empty.zip", lib));
        assertEquals(ErrorCode.JDBC_DRIVER_INVALID, ex.getErrorCode());
    }
}
