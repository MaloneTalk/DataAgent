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

import io.github.malonetalk.enums.DatasourceTestStatus;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.infrastructure.datasource.DynamicDataSourceManager;
import io.github.malonetalk.infrastructure.datasource.SchemaReader;
import io.github.malonetalk.model.bo.DatasourceTestBo;
import io.github.malonetalk.model.bo.PhysicalTableBo;
import io.github.malonetalk.model.converter.DatasourceConverter;
import io.github.malonetalk.model.dto.DatasourceDto;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.service.datasource.DatasourceInspectionService;
import io.github.malonetalk.service.datasource.DatasourceQueryService;
import io.github.malonetalk.service.datasource.DatasourceService;
import io.github.malonetalk.service.datasource.JdbcDriverQueryService;
import io.github.malonetalk.service.datasource.TableAvailabilityService;
import io.github.malonetalk.utils.CredentialEncryptor;
import java.sql.SQLException;
import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class DatasourceInspectionServiceImpl implements DatasourceInspectionService {

    private final DatasourceService datasourceService;
    private final DatasourceQueryService queries;
    private final JdbcDriverQueryService jdbcDrivers;
    private final DynamicDataSourceManager dynamicDataSourceManager;
    private final SchemaReader schemaReader;
    private final DatasourceConverter converter;
    private final TableAvailabilityService csvAccess;
    private final CredentialEncryptor encryption;

    @Override
    public DatasourceTestBo testConnection(Integer id) {
        DatasourcePo datasource = queries.requireById(id);
        DatasourceTestBo result;
        try {
            result = testConnection(datasource);
        } catch (BusinessException e) {
            datasourceService.updateTestStatus(id, DatasourceTestStatus.FAILED);
            throw e;
        }
        datasourceService.updateTestStatus(
                id, result.success() ? DatasourceTestStatus.SUCCESS : DatasourceTestStatus.FAILED);
        return result;
    }

    @Override
    public DatasourceTestBo testConfiguration(DatasourceDto request) {
        DatasourcePo datasource = converter.toPo(request, encryption);
        datasource.setType(jdbcDrivers.resolveTemplate(request.driverId()).getCode());
        return testConnection(datasource);
    }

    private DatasourceTestBo testConnection(DatasourcePo datasource) {
        try {
            boolean success = dynamicDataSourceManager.testConnection(datasource);

            return new DatasourceTestBo(success, success ? "连接成功" : "连接验证失败，请检查数据库是否可用");
        } catch (BusinessException e) {
            throw e;
        } catch (SQLException | RuntimeException e) {
            if (e instanceof SQLException) {
                // 用户正在验证连接配置，预期的连通性失败只记摘要，不输出连接参数。
                log.warn(
                        "Datasource connection test rejected: datasourceId={}, errorType={}",
                        datasource.getId(),
                        e.getClass().getSimpleName());
            } else {
                log.error(
                        "Datasource connection test failed: datasourceId={}",
                        datasource.getId(),
                        e);
            }

            return new DatasourceTestBo(false, "连接失败，请检查地址、端口、数据库名、账号密码及网络");
        }
    }

    @Override
    public List<PhysicalTableBo> listPhysicalTables(Integer id) {
        DatasourcePo datasource = queries.requireById(id);

        var ready = csvAccess.readyFilter(datasource);
        return schemaReader.getTables(datasource).stream()
                .filter(table -> ready.test(table.tableName()))
                .map(
                        table ->
                                new PhysicalTableBo(
                                        table.tableName(), table.objectType(), table.remarks()))
                .sorted(
                        Comparator.comparing(
                                PhysicalTableBo::tableName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }
}
