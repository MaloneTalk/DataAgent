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
package io.github.malonetalk.service.datasource.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.infrastructure.datasource.BuiltinJdbcDriverRegistry;
import io.github.malonetalk.infrastructure.jdbc.driver.JdbcDriverArtifactStore;
import io.github.malonetalk.infrastructure.jdbc.driver.JdbcDriverClassLoaderManager;
import io.github.malonetalk.mapper.DatasourceMapper;
import io.github.malonetalk.mapper.JdbcDriverArtifactMapper;
import io.github.malonetalk.mapper.JdbcDriverMapper;
import io.github.malonetalk.model.bo.JdbcDriverBo;
import io.github.malonetalk.model.dto.JdbcDriverClassDto;
import io.github.malonetalk.model.dto.JdbcDriverDto;
import io.github.malonetalk.model.po.JdbcDriverPo;
import io.github.malonetalk.service.datasource.JdbcDriverQueryService;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;

class JdbcDriverServiceImplTest {

    private final JdbcDriverMapper driverMapper = mock(JdbcDriverMapper.class);
    private final JdbcDriverArtifactMapper artifactMapper = mock(JdbcDriverArtifactMapper.class);
    private final DatasourceMapper datasourceMapper = mock(DatasourceMapper.class);
    private final JdbcDriverQueryService queries = mock(JdbcDriverQueryService.class);
    private final JdbcDriverArtifactStore store = mock(JdbcDriverArtifactStore.class);
    private final JdbcDriverClassLoaderManager classLoaderManager =
            mock(JdbcDriverClassLoaderManager.class);
    private final JdbcDriverInstallDispatcher dispatcher = mock(JdbcDriverInstallDispatcher.class);
    private final BuiltinJdbcDriverRegistry builtinDrivers = mock(BuiltinJdbcDriverRegistry.class);
    private final JdbcDriverServiceImpl service =
            new JdbcDriverServiceImpl(
                    driverMapper,
                    artifactMapper,
                    datasourceMapper,
                    queries,
                    store,
                    classLoaderManager,
                    dispatcher,
                    builtinDrivers,
                    new io.github.malonetalk.infrastructure.lock.LocalKeyedLock());

    @Test
    void reusesExistingReadyDriverForSameCoordinates() {
        JdbcDriverPo driver = new JdbcDriverPo();
        driver.setId(3);
        driver.setStatus("READY");
        JdbcDriverBo existing = new JdbcDriverBo(driver, List.of(), "custom");
        when(queries.findByCoordinates("test.group", "fake-driver", "1.0.0"))
                .thenReturn(List.of(driver));
        when(queries.requireById(3)).thenReturn(existing);

        JdbcDriverBo result =
                service.install(
                        new JdbcDriverDto("test.group:fake-driver:1.0.0", null, null, "desc"));

        assertSame(existing, result);
        verifyNoInteractions(dispatcher, driverMapper, store, classLoaderManager);
    }

    @Test
    void createsInstallingRecordAndSubmitsBackgroundTask() {
        when(queries.findByCoordinates(any(), any(), any())).thenReturn(List.of());
        when(driverMapper.insert(any(JdbcDriverPo.class)))
                .thenAnswer(
                        invocation -> {
                            JdbcDriverPo po = invocation.getArgument(0);
                            po.setId(11);
                            return 1;
                        });
        JdbcDriverPo installing = new JdbcDriverPo();
        installing.setId(11);
        installing.setStatus("INSTALLING");
        when(queries.requireById(11)).thenReturn(new JdbcDriverBo(installing, List.of(), "custom"));

        service.install(
                new JdbcDriverDto("test.group:fake-driver:1.0.0", "My Fake Driver", null, "desc"));

        var inserted = ArgumentCaptor.forClass(JdbcDriverPo.class);
        verify(driverMapper).insert(inserted.capture());
        assertEquals("My Fake Driver", inserted.getValue().getName());
        assertEquals("INSTALLING", inserted.getValue().getStatus());
        verify(dispatcher).submit(11, "test.group:fake-driver:1.0.0", null, null);
    }

    @Test
    void addsAnotherDriverClassReusingExistingBundle() {
        JdbcDriverPo first = new JdbcDriverPo();
        first.setId(20);
        first.setStatus("READY");
        first.setDriverClassName("a.Driver");
        first.setCandidateDriverClasses("a.Driver,b.Driver");
        first.setGroupId("test.group");
        first.setArtifactId("multi-driver");
        first.setVersion("1.0.0");
        when(queries.findByCoordinates("test.group", "multi-driver", "1.0.0"))
                .thenReturn(List.of(first));
        when(driverMapper.insert(any(JdbcDriverPo.class)))
                .thenAnswer(
                        invocation -> {
                            JdbcDriverPo po = invocation.getArgument(0);
                            po.setId(21);
                            return 1;
                        });
        JdbcDriverPo created = new JdbcDriverPo();
        created.setId(21);
        created.setStatus("INSTALLING");
        when(queries.requireById(21)).thenReturn(new JdbcDriverBo(created, List.of(), "custom"));

        service.install(new JdbcDriverDto("test.group:multi-driver:1.0.0", null, "b.Driver", ""));

        verify(dispatcher).submit(21, "test.group:multi-driver:1.0.0", "b.Driver", 20);
    }

    @Test
    void reusesBuiltinMysqlWhenInstallingMatchingCoordinates() {
        var builtin = new JdbcDriverBo(new JdbcDriverPo(), List.of(), "mysql");
        builtin.driver().setId(-1);
        builtin.driver().setStatus("READY");
        builtin.driver().setDriverClassName("com.mysql.cj.jdbc.Driver");
        builtin.driver().setCandidateDriverClasses("com.mysql.cj.jdbc.Driver");
        when(queries.findByCoordinates("com.mysql", "mysql-connector-j", "9.6.0"))
                .thenReturn(List.of(builtin.driver()));
        when(queries.requireById(-1)).thenReturn(builtin);

        var result =
                service.install(
                        new JdbcDriverDto("com.mysql:mysql-connector-j:9.6.0", null, null, ""));

        assertSame(builtin, result);
        verifyNoInteractions(dispatcher, driverMapper, store, classLoaderManager);
    }

    @Test
    void rejectsUnknownCandidateDriverClass() {
        JdbcDriverPo driver = new JdbcDriverPo();
        driver.setId(5);
        driver.setStatus("PENDING_CONFIRM");
        driver.setCandidateDriverClasses("a.Driver,b.Driver");
        when(queries.requireById(5)).thenReturn(new JdbcDriverBo(driver, List.of(), "custom"));

        BusinessException ex =
                assertThrows(
                        BusinessException.class,
                        () -> service.confirmDriverClass(5, new JdbcDriverClassDto("c.Driver")));

        assertEquals(ErrorCode.JDBC_DRIVER_CLASS_REQUIRED, ex.getErrorCode());
        verifyNoInteractions(store, classLoaderManager, driverMapper);
    }

    @Test
    void refusesDeletingDriverWhileInstalling() {
        JdbcDriverPo driver = new JdbcDriverPo();
        driver.setId(7);
        driver.setStatus("INSTALLING");
        when(queries.requireById(7)).thenReturn(new JdbcDriverBo(driver, List.of(), "custom"));

        BusinessException ex = assertThrows(BusinessException.class, () -> service.deleteById(7));

        assertEquals(ErrorCode.DATA_CONFLICT, ex.getErrorCode());
        verifyNoInteractions(classLoaderManager, store, artifactMapper, driverMapper);
    }

    @Test
    void refusesDeletingDriverStillReferencedByDatasource() {
        JdbcDriverPo driver = new JdbcDriverPo();
        driver.setId(6);
        driver.setStatus("READY");
        when(queries.requireById(6)).thenReturn(new JdbcDriverBo(driver, List.of(), "custom"));
        when(datasourceMapper.selectCount(any())).thenReturn(2L);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.deleteById(6));

        assertEquals(ErrorCode.JDBC_DRIVER_IN_USE, ex.getErrorCode());
        verifyNoInteractions(classLoaderManager, store, artifactMapper, driverMapper);
    }

    @Test
    void uploadCreatesInstallingRecordAndSavesSourceFile(@TempDir Path tempDir) throws Exception {
        when(driverMapper.insert(any(JdbcDriverPo.class)))
                .thenAnswer(
                        invocation -> {
                            JdbcDriverPo po = invocation.getArgument(0);
                            po.setId(31);
                            return 1;
                        });
        Path target = tempDir.resolve("source.jar");
        when(store.uploadFilePath(31, "jar")).thenReturn(target);
        JdbcDriverPo installing = new JdbcDriverPo();
        installing.setId(31);
        installing.setSourceType("UPLOAD");
        installing.setOriginalFileName("custom-driver.jar");
        installing.setStatus("INSTALLING");
        when(queries.requireById(31)).thenReturn(new JdbcDriverBo(installing, List.of(), "custom"));
        MockMultipartFile file =
                new MockMultipartFile(
                        "file",
                        "custom-driver.jar",
                        "application/java-archive",
                        new byte[] {1, 2, 3});

        JdbcDriverBo result = service.upload(file, "Custom", "desc");

        assertEquals(31, result.driver().getId());
        assertTrue(Files.isRegularFile(target));
        var inserted = ArgumentCaptor.forClass(JdbcDriverPo.class);
        verify(driverMapper).insert(inserted.capture());
        assertEquals("UPLOAD", inserted.getValue().getSourceType());
        assertEquals("custom-driver.jar", inserted.getValue().getOriginalFileName());
        assertEquals("INSTALLING", inserted.getValue().getStatus());
        verify(dispatcher).submitUploaded(31);
    }
}
