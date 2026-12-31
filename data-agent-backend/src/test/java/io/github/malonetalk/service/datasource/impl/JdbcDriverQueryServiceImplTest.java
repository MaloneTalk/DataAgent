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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.infrastructure.datasource.BuiltinJdbcDriverRegistry;
import io.github.malonetalk.infrastructure.datasource.DataSourceType;
import io.github.malonetalk.mapper.DatasourceMapper;
import io.github.malonetalk.mapper.JdbcDriverArtifactMapper;
import io.github.malonetalk.mapper.JdbcDriverMapper;
import io.github.malonetalk.model.converter.JdbcDriverConverter;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.model.po.JdbcDriverArtifactPo;
import io.github.malonetalk.model.po.JdbcDriverPo;
import io.github.malonetalk.properties.JdbcDriverProperties;
import java.util.List;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

class JdbcDriverQueryServiceImplTest {

    private final JdbcDriverMapper driverMapper = mock(JdbcDriverMapper.class);
    private final JdbcDriverArtifactMapper artifactMapper = mock(JdbcDriverArtifactMapper.class);
    private final DatasourceMapper datasourceMapper = mock(DatasourceMapper.class);
    private final JdbcDriverProperties driverProperties = new JdbcDriverProperties();
    private final BuiltinJdbcDriverRegistry builtinDrivers =
            new BuiltinJdbcDriverRegistry(driverProperties);
    private final JdbcDriverQueryServiceImpl service =
            new JdbcDriverQueryServiceImpl(
                    driverMapper,
                    artifactMapper,
                    datasourceMapper,
                    Mappers.getMapper(JdbcDriverConverter.class),
                    builtinDrivers);

    @BeforeEach
    void setUpTableInfo() {
        JdbcDriverProperties.BuiltinDriver mysql = new JdbcDriverProperties.BuiltinDriver();
        mysql.setId(-1);
        mysql.setName("MySQL");
        mysql.setDriverClassName("com.mysql.cj.jdbc.Driver");
        mysql.setGroupId("com.mysql");
        mysql.setArtifactId("mysql-connector-j");
        mysql.setVersion("9.6.0");
        mysql.setDescription("后端内置 MySQL 驱动");
        driverProperties.setBuiltins(List.of(mysql));
        MybatisConfiguration configuration = new MybatisConfiguration();
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(configuration, "");
        TableInfoHelper.initTableInfo(assistant, JdbcDriverPo.class);
        TableInfoHelper.initTableInfo(assistant, JdbcDriverArtifactPo.class);
        TableInfoHelper.initTableInfo(assistant, DatasourcePo.class);
    }

    @Test
    void emptyDriverListFallsBackToBuiltinMysql() {
        when(driverMapper.selectList(any())).thenReturn(List.of());
        when(datasourceMapper.selectList(any())).thenReturn(List.of());

        var drivers = service.findAll();

        assertEquals(1, drivers.size());
        var driver = drivers.get(0).driver();
        assertEquals(-1, driver.getId());
        assertEquals("MySQL", driver.getName());
        assertEquals("com.mysql.cj.jdbc.Driver", driver.getDriverClassName());
        assertEquals("READY", driver.getStatus());
        assertTrue(drivers.get(0).artifacts().isEmpty());
        assertEquals("mysql", drivers.get(0).templateCode());
        verifyNoInteractions(artifactMapper);
    }

    @Test
    void installedDriversKeepBuiltinMysqlInList() {
        JdbcDriverPo postgres = new JdbcDriverPo();
        postgres.setId(2);
        postgres.setCreateTime(java.time.LocalDateTime.now());
        postgres.setDriverClassName("org.postgresql.Driver");
        postgres.setStatus("READY");
        when(driverMapper.selectList(any())).thenReturn(List.of(postgres));
        when(artifactMapper.selectList(any())).thenReturn(List.of());
        when(datasourceMapper.selectList(any())).thenReturn(List.of());

        var drivers = service.findAll();

        assertEquals(2, drivers.size());
        assertEquals(-1, drivers.get(0).driver().getId());
        assertEquals("mysql", drivers.get(0).templateCode());
        assertEquals(2, drivers.get(1).driver().getId());
        assertEquals("postgresql", drivers.get(1).templateCode());
    }

    @Test
    void builtinMysqlCoordinatesResolveToBuiltinDriver() {
        when(driverMapper.selectList(any())).thenReturn(List.of());
        when(datasourceMapper.selectCount(any())).thenReturn(0L);
        JdbcDriverPo builtin = service.requireById(-1).driver();

        var drivers =
                service.findByCoordinates(
                        builtin.getGroupId(), builtin.getArtifactId(), builtin.getVersion());

        assertEquals(1, drivers.size());
        assertEquals(-1, drivers.get(0).getId());
        assertEquals("com.mysql.cj.jdbc.Driver", drivers.get(0).getDriverClassName());
    }

    @Test
    void resolvesTemplateFromDriverClassName() {
        JdbcDriverPo postgres = new JdbcDriverPo();
        postgres.setId(2);
        postgres.setDriverClassName("org.postgresql.Driver");
        postgres.setStatus("READY");
        when(driverMapper.selectById(2)).thenReturn(postgres);

        JdbcDriverPo custom = new JdbcDriverPo();
        custom.setId(3);
        custom.setDriverClassName("com.example.CustomDriver");
        custom.setStatus("READY");
        when(driverMapper.selectById(3)).thenReturn(custom);

        assertEquals(DataSourceType.MYSQL, service.resolveTemplate(-1));
        assertEquals(DataSourceType.POSTGRESQL, service.resolveTemplate(2));
        assertEquals(DataSourceType.CUSTOM, service.resolveTemplate(3));

        BusinessException ex =
                assertThrows(BusinessException.class, () -> service.resolveTemplate(9));
        assertEquals(ErrorCode.JDBC_DRIVER_NOT_FOUND, ex.getErrorCode());
    }
}
