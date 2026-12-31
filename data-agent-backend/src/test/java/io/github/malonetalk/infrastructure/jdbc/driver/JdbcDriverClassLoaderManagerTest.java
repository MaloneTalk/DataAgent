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
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.properties.JdbcDriverProperties;
import java.nio.file.Path;
import java.sql.Driver;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JdbcDriverClassLoaderManagerTest {

    @Test
    void loadsDriverIsolatedFromExternalJar(@TempDir Path tempDir) throws Exception {
        JdbcDriverArtifactStore store = store(tempDir);
        JdbcDriverClassLoaderManager manager = new JdbcDriverClassLoaderManager(store);
        Path lib = store.prepareLibDirectory(7);
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put(
                JdbcDriverTestSupport.classNameEntry(FakeJdbcDriver.class),
                JdbcDriverTestSupport.classBytes(FakeJdbcDriver.class));
        entries.put(
                "META-INF/services/java.sql.Driver",
                JdbcDriverTestSupport.utf8(FakeJdbcDriver.class.getName() + "\n"));
        JdbcDriverTestSupport.writeJar(lib.resolve("fake-driver.jar"), entries);
        store.writeDescriptor(7, FakeJdbcDriver.class.getName(), List.of("fake-driver.jar"));

        LoadedJdbcDriver loaded = manager.load(7);

        assertEquals(FakeJdbcDriver.class.getName(), loaded.driverClassName());
        assertTrue(Driver.class.isAssignableFrom(loaded.driver().getClass()));
        assertNotSame(FakeJdbcDriver.class, loaded.driver().getClass());
        manager.close(7);
    }

    @Test
    void missingDescriptorThrowsBusinessException(@TempDir Path tempDir) {
        JdbcDriverArtifactStore store = store(tempDir);
        JdbcDriverClassLoaderManager manager = new JdbcDriverClassLoaderManager(store);

        BusinessException ex = assertThrows(BusinessException.class, () -> manager.load(9));
        assertEquals(ErrorCode.JDBC_DRIVER_NOT_FOUND, ex.getErrorCode());
    }

    private JdbcDriverArtifactStore store(Path tempDir) {
        JdbcDriverProperties properties = new JdbcDriverProperties();
        properties.setDirectory(tempDir.resolve("drivers"));
        return new JdbcDriverArtifactStore(properties, new ObjectMapper());
    }
}
