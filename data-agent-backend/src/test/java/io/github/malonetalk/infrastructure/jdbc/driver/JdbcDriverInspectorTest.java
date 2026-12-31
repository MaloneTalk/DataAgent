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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JdbcDriverInspectorTest {

    private final JdbcDriverInspector inspector = new JdbcDriverInspector();

    @Test
    void findsDriverFromServiceDeclaration(@TempDir Path tempDir) throws Exception {
        Path lib = tempDir.resolve("lib");
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put(
                JdbcDriverTestSupport.classNameEntry(FakeJdbcDriver.class),
                JdbcDriverTestSupport.classBytes(FakeJdbcDriver.class));
        entries.put(
                "META-INF/services/java.sql.Driver",
                JdbcDriverTestSupport.utf8(FakeJdbcDriver.class.getName() + "\n"));
        JdbcDriverTestSupport.writeJar(lib.resolve("fake-driver.jar"), entries);

        assertEquals(List.of(FakeJdbcDriver.class.getName()), inspector.inspect(lib));
    }

    @Test
    void fallsBackToClassScanWithoutServiceDeclaration(@TempDir Path tempDir) throws Exception {
        Path lib = tempDir.resolve("lib");
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put(
                JdbcDriverTestSupport.classNameEntry(FakeJdbcDriver.class),
                JdbcDriverTestSupport.classBytes(FakeJdbcDriver.class));
        JdbcDriverTestSupport.writeJar(lib.resolve("fake-driver.jar"), entries);

        assertEquals(List.of(FakeJdbcDriver.class.getName()), inspector.inspect(lib));
    }

    @Test
    void ignoresJarWithoutDriverImplementation(@TempDir Path tempDir) throws Exception {
        Path lib = tempDir.resolve("lib");
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("META-INF/MANIFEST.MF", JdbcDriverTestSupport.utf8("Manifest-Version: 1.0\n"));
        JdbcDriverTestSupport.writeJar(lib.resolve("empty.jar"), entries);

        assertTrue(inspector.inspect(lib).isEmpty());
    }
}
