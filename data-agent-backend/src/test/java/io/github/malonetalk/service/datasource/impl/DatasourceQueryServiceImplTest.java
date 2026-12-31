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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import io.github.malonetalk.infrastructure.datasource.BuiltinJdbcDriverRegistry;
import io.github.malonetalk.mapper.DatasourceMapper;
import io.github.malonetalk.model.bo.BuiltinJdbcDriverBo;
import io.github.malonetalk.model.bo.JdbcDriverBo;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.model.po.JdbcDriverPo;
import io.github.malonetalk.service.datasource.JdbcDriverQueryService;
import java.util.List;
import java.util.Optional;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DatasourceQueryServiceImplTest {

    private final DatasourceMapper datasourceMapper = mock(DatasourceMapper.class);
    private final JdbcDriverQueryService jdbcDrivers = mock(JdbcDriverQueryService.class);
    private final BuiltinJdbcDriverRegistry builtinDrivers = mock(BuiltinJdbcDriverRegistry.class);
    private final DatasourceQueryServiceImpl service =
            new DatasourceQueryServiceImpl(datasourceMapper, jdbcDrivers, builtinDrivers);

    @BeforeEach
    void setUpTableInfo() {
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), ""), DatasourcePo.class);
    }

    @Test
    void resolvesDriverDisplayNameAndInvalidState() {
        DatasourcePo builtin = datasource(1, "DATABASE", "mysql", -1, null);
        DatasourcePo postgres = datasource(2, "DATABASE", "postgresql", 5, null);
        DatasourcePo missing = datasource(3, "DATABASE", "postgresql", 6, null);
        DatasourcePo csv = datasource(4, "CSV", "mysql", null, null);
        JdbcDriverPo postgresDriver = new JdbcDriverPo();
        postgresDriver.setId(5);
        postgresDriver.setName("postgresql");
        postgresDriver.setStatus("READY");
        when(builtinDrivers.findById(-1))
                .thenReturn(
                        Optional.of(
                                new BuiltinJdbcDriverBo(
                                        -1,
                                        "MySQL",
                                        "com.mysql",
                                        "mysql-connector-j",
                                        "9.6.0",
                                        "com.mysql.cj.jdbc.Driver",
                                        null,
                                        "mysql")));
        when(datasourceMapper.selectList(any()))
                .thenReturn(List.of(builtin, postgres, missing, csv));
        when(jdbcDrivers.findAll())
                .thenReturn(List.of(new JdbcDriverBo(postgresDriver, List.of(), "postgresql")));

        var views = service.findAllViews();

        assertEquals("MySQL", views.get(0).driverName());
        assertTrue(views.get(0).driverValid());
        assertEquals("postgresql", views.get(1).driverName());
        assertTrue(views.get(1).driverValid());
        assertNull(views.get(2).driverName());
        assertFalse(views.get(2).driverValid());
        assertEquals("MySQL", views.get(3).driverName());
        assertTrue(views.get(3).driverValid());
    }

    private DatasourcePo datasource(
            Integer id, String sourceType, String type, Integer driverId, String name) {
        DatasourcePo datasource = new DatasourcePo();
        datasource.setId(id);
        datasource.setName("ds-" + id);
        datasource.setSourceType(sourceType);
        datasource.setType(type);
        datasource.setDriverId(driverId);
        return datasource;
    }
}
