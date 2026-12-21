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
package io.github.malonetalk.service.datasource.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.infrastructure.jdbc.driver.JdbcDriverArtifactStore;
import io.github.malonetalk.infrastructure.jdbc.driver.JdbcDriverClassLoaderManager;
import io.github.malonetalk.infrastructure.jdbc.driver.JdbcDriverInspector;
import io.github.malonetalk.infrastructure.jdbc.driver.MavenJdbcDriverResolver;
import io.github.malonetalk.mapper.DatasourceMapper;
import io.github.malonetalk.mapper.JdbcDriverArtifactMapper;
import io.github.malonetalk.mapper.JdbcDriverMapper;
import io.github.malonetalk.model.bo.JdbcDriverBo;
import io.github.malonetalk.model.bo.JdbcDriverResolutionBo;
import io.github.malonetalk.model.converter.JdbcDriverConverter;
import io.github.malonetalk.model.dto.JdbcDriverClassDto;
import io.github.malonetalk.model.dto.JdbcDriverDto;
import io.github.malonetalk.model.po.JdbcDriverArtifactPo;
import io.github.malonetalk.model.po.JdbcDriverPo;
import io.github.malonetalk.service.datasource.JdbcDriverQueryService;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mapstruct.factory.Mappers;

class JdbcDriverServiceImplTest {

    private final JdbcDriverMapper driverMapper = mock(JdbcDriverMapper.class);
    private final JdbcDriverArtifactMapper artifactMapper = mock(JdbcDriverArtifactMapper.class);
    private final DatasourceMapper datasourceMapper = mock(DatasourceMapper.class);
    private final JdbcDriverQueryService queries = mock(JdbcDriverQueryService.class);
    private final JdbcDriverConverter converter = Mappers.getMapper(JdbcDriverConverter.class);
    private final MavenJdbcDriverResolver resolver = mock(MavenJdbcDriverResolver.class);
    private final JdbcDriverArtifactStore store = mock(JdbcDriverArtifactStore.class);
    private final JdbcDriverInspector inspector = mock(JdbcDriverInspector.class);
    private final JdbcDriverClassLoaderManager classLoaderManager =
            mock(JdbcDriverClassLoaderManager.class);
    private final JdbcDriverServiceImpl service =
            new JdbcDriverServiceImpl(
                    driverMapper,
                    artifactMapper,
                    datasourceMapper,
                    queries,
                    converter,
                    resolver,
                    store,
                    inspector,
                    classLoaderManager);

    @Test
    void reusesExistingReadyDriverForSameCoordinates() {
        JdbcDriverPo driver = new JdbcDriverPo();
        driver.setId(3);
        JdbcDriverBo existing = new JdbcDriverBo(driver, List.of(), "custom");
        when(queries.findReadyByCoordinates("test.group", "fake-driver", "1.0.0"))
                .thenReturn(Optional.of(driver));
        when(queries.requireById(3)).thenReturn(existing);

        JdbcDriverBo result =
                service.install(new JdbcDriverDto("test.group:fake-driver:1.0.0", "desc"));

        assertSame(existing, result);
        verifyNoInteractions(resolver, inspector, driverMapper, store);
    }

    @Test
    void cleansUpFailedInstallWhenNoDriverClassFound(@TempDir Path tempDir) throws Exception {
        when(queries.findReadyByCoordinates(anyString(), anyString(), anyString()))
                .thenReturn(Optional.empty());
        when(driverMapper.insert(any(JdbcDriverPo.class)))
                .thenAnswer(
                        invocation -> {
                            JdbcDriverPo po = invocation.getArgument(0);
                            po.setId(11);
                            return 1;
                        });
        when(store.prepareLibDirectory(11)).thenReturn(tempDir.resolve("lib"));
        when(store.driverDirectory(11)).thenReturn(tempDir);
        when(resolver.resolve(anyString(), any(Path.class)))
                .thenReturn(new JdbcDriverResolutionBo("http://repo", List.of()));
        when(inspector.inspect(any(Path.class))).thenReturn(List.of());

        BusinessException ex =
                assertThrows(
                        BusinessException.class,
                        () ->
                                service.install(
                                        new JdbcDriverDto("test.group:fake-driver:1.0.0", "")));

        assertEquals(ErrorCode.JDBC_DRIVER_INVALID, ex.getErrorCode());
        verify(driverMapper).deleteById(11);
        verify(artifactMapper).delete(anyArtifactWrapper());
        verify(store).deleteDriverDirectory(11);
        verify(classLoaderManager).close(11);
    }

    @Test
    void rejectsUnknownCandidateDriverClass() {
        JdbcDriverPo driver = new JdbcDriverPo();
        driver.setId(5);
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
    void refusesDeletingDriverStillReferencedByDatasource() {
        JdbcDriverPo driver = new JdbcDriverPo();
        driver.setId(6);
        when(queries.requireById(6)).thenReturn(new JdbcDriverBo(driver, List.of(), "custom"));
        when(datasourceMapper.selectCount(any())).thenReturn(2L);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.deleteById(6));

        assertEquals(ErrorCode.JDBC_DRIVER_IN_USE, ex.getErrorCode());
        verifyNoInteractions(classLoaderManager, store, artifactMapper, driverMapper);
    }

    @SuppressWarnings("unchecked")
    private Wrapper<JdbcDriverArtifactPo> anyArtifactWrapper() {
        return any(Wrapper.class);
    }
}
