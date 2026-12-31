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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.malonetalk.properties.JdbcDriverProperties;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JdbcDriverArtifactStoreTest {

    @Test
    void writesReadsAndDeletesDriverDescriptor(@TempDir Path tempDir) throws Exception {
        JdbcDriverProperties properties = new JdbcDriverProperties();
        properties.setDirectory(tempDir.resolve("drivers"));
        JdbcDriverArtifactStore store = new JdbcDriverArtifactStore(properties, new ObjectMapper());

        Path lib = store.prepareLibDirectory(5);
        Files.writeString(lib.resolve("driver.jar"), "jar");
        store.writeDescriptor(5, FakeJdbcDriver.class.getName(), List.of("driver.jar"));

        var descriptor = store.readDescriptor(5);
        assertTrue(descriptor.isPresent());
        assertEquals(FakeJdbcDriver.class.getName(), descriptor.get().driverClassName());
        assertEquals(List.of("driver.jar"), descriptor.get().jars());

        store.deleteDescriptor(5);
        assertFalse(store.readDescriptor(5).isPresent());

        store.deleteDriverDirectory(5);
        assertFalse(Files.exists(store.driverDirectory(5)));
    }

    @Test
    void missingDescriptorReturnsEmpty(@TempDir Path tempDir) {
        JdbcDriverProperties properties = new JdbcDriverProperties();
        properties.setDirectory(tempDir.resolve("drivers"));
        JdbcDriverArtifactStore store = new JdbcDriverArtifactStore(properties, new ObjectMapper());

        assertTrue(store.readDescriptor(1).isEmpty());
    }
}
