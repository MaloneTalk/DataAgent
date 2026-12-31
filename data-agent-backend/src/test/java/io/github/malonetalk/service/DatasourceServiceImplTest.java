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
package io.github.malonetalk.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import io.github.malonetalk.enums.DatasourceTestStatus;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.infrastructure.datasource.BuiltinJdbcDriverRegistry;
import io.github.malonetalk.infrastructure.datasource.DataSourceType;
import io.github.malonetalk.infrastructure.datasource.DynamicDataSourceManager;
import io.github.malonetalk.mapper.DatasourceMapper;
import io.github.malonetalk.model.converter.DatasourceConverter;
import io.github.malonetalk.model.dto.DatasourceDto;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.properties.EncryptionProperties;
import io.github.malonetalk.service.datasource.DatasourceQueryService;
import io.github.malonetalk.service.datasource.DatasourceService;
import io.github.malonetalk.service.datasource.JdbcDriverQueryService;
import io.github.malonetalk.service.datasource.impl.DatasourceQueryServiceImpl;
import io.github.malonetalk.service.datasource.impl.DatasourceServiceImpl;
import io.github.malonetalk.utils.CredentialEncryptor;
import java.security.SecureRandom;
import java.sql.SQLException;
import java.util.Base64;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;

class DatasourceServiceImplTest {
    private final DatasourceMapper mapper = mock(DatasourceMapper.class);
    private final DynamicDataSourceManager manager = mock(DynamicDataSourceManager.class);
    private final JdbcDriverQueryService jdbcDrivers = mock(JdbcDriverQueryService.class);
    private final DatasourceQueryService queryService =
            new DatasourceQueryServiceImpl(
                    mapper, jdbcDrivers, mock(BuiltinJdbcDriverRegistry.class));
    private final CredentialEncryptor encryption = new CredentialEncryptor(propertiesWithKey());
    private final DatasourceService service =
            new DatasourceServiceImpl(
                    mapper,
                    manager,
                    Mappers.getMapper(DatasourceConverter.class),
                    jdbcDrivers,
                    encryption,
                    queryService);
    private final DatasourceDto request =
            DatasourceDto.builder().name("test").driverId(1).host("localhost").port(3306).build();

    @BeforeEach
    void setUp() {
        when(jdbcDrivers.resolveTemplate(1)).thenReturn(DataSourceType.MYSQL);
    }

    @Test
    void saveTestsBeforeInsertingSuccessfulStatus() throws Exception {
        when(manager.testConnection(any())).thenReturn(true);
        when(mapper.insert(any(DatasourcePo.class))).thenReturn(1);
        service.save(request);
        var order = inOrder(manager, mapper);
        order.verify(manager).testConnection(any());
        var inserted = ArgumentCaptor.forClass(DatasourcePo.class);
        order.verify(mapper).insert(inserted.capture());
        assertEquals("SUCCESS", inserted.getValue().getTestStatus());
    }

    @Test
    void unsuccessfulValidationCannotBeSaved() throws Exception {
        when(manager.testConnection(any())).thenReturn(false);
        assertThrows(BusinessException.class, () -> service.save(request));
        verifyNoInteractions(mapper);
    }

    @Test
    void connectionExceptionCannotBeSaved() throws Exception {
        when(manager.testConnection(any())).thenThrow(new SQLException("unreachable"));
        assertThrows(BusinessException.class, () -> service.save(request));
        verifyNoInteractions(mapper);
    }

    @Test
    void editExplicitlyClearsPersistedTestStatus() {
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), ""), DatasourcePo.class);
        DatasourcePo saved = new DatasourcePo();
        saved.setId(1);
        saved.setTestStatus("SUCCESS");
        when(mapper.selectById(1)).thenReturn(saved);
        when(mapper.update(any(DatasourcePo.class), any())).thenReturn(1);
        service.update(1, request);
        var wrapper = ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(mapper).update(eq(saved), wrapper.capture());
        assertNull(saved.getTestStatus());
        assertTrue(wrapper.getValue().getSqlSet().contains("test_status="));
        assertTrue(wrapper.getValue().getParamNameValuePairs().containsValue(null));
        verify(manager).removeDataSource(1);
    }

    @Test
    void testStatusUpdateDoesNotRewriteConnectionSettings() {
        when(mapper.updateById(any(DatasourcePo.class))).thenReturn(1);
        service.updateTestStatus(1, DatasourceTestStatus.FAILED);
        var update = ArgumentCaptor.forClass(DatasourcePo.class);
        verify(mapper).updateById(update.capture());
        assertEquals(1, update.getValue().getId());
        assertEquals("FAILED", update.getValue().getTestStatus());
        assertNull(update.getValue().getPassword());
        assertNull(update.getValue().getHost());
    }

    @Test
    void saveRejectsMissingOrUnreadyDriver() {
        when(jdbcDrivers.resolveTemplate(99))
                .thenThrow(
                        BusinessErrorBuilder.forType(ErrorType.JDBC_DRIVER_NOT_FOUND)
                                .message("driver missing")
                                .toException());
        DatasourceDto missing =
                DatasourceDto.builder()
                        .name("custom")
                        .driverId(99)
                        .connectionUrl("jdbc:custom://localhost/db")
                        .build();

        BusinessException ex = assertThrows(BusinessException.class, () -> service.save(missing));

        assertEquals(ErrorCode.JDBC_DRIVER_NOT_FOUND, ex.getErrorCode());
        verifyNoInteractions(manager, mapper);
    }

    @Test
    void saveRejectsCustomTemplateWithoutManualUrl() {
        when(jdbcDrivers.resolveTemplate(1)).thenReturn(DataSourceType.CUSTOM);
        DatasourceDto custom = DatasourceDto.builder().name("custom").driverId(1).build();

        BusinessException ex = assertThrows(BusinessException.class, () -> service.save(custom));

        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        verifyNoInteractions(manager, mapper);
    }

    @Test
    void saveAcceptsBuiltinMysqlDriverWithNegativeId() throws Exception {
        when(jdbcDrivers.resolveTemplate(-1)).thenReturn(DataSourceType.MYSQL);
        when(manager.testConnection(any())).thenReturn(true);
        when(mapper.insert(any(DatasourcePo.class))).thenReturn(1);
        DatasourceDto builtin =
                DatasourceDto.builder()
                        .name("builtin-mysql")
                        .driverId(-1)
                        .host("localhost")
                        .port(3306)
                        .build();

        service.save(builtin);

        verify(mapper).insert(any(DatasourcePo.class));
    }

    @Test
    void saveEncryptsPasswordBeforeInsert() throws Exception {
        when(manager.testConnection(any())).thenReturn(true);
        when(mapper.insert(any(DatasourcePo.class))).thenReturn(1);
        DatasourceDto withPassword =
                DatasourceDto.builder()
                        .name("test")
                        .driverId(1)
                        .host("localhost")
                        .port(3306)
                        .password("secret")
                        .build();
        service.save(withPassword);
        var inserted = ArgumentCaptor.forClass(DatasourcePo.class);
        verify(mapper).insert(inserted.capture());
        assertTrue(inserted.getValue().getPassword().startsWith("enc:v1:"));
    }

    private static EncryptionProperties propertiesWithKey() {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        EncryptionProperties props = new EncryptionProperties();
        props.setMasterKey(Base64.getEncoder().encodeToString(key));
        return props;
    }
}
