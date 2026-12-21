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

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.github.malonetalk.enums.DatasourceSourceType;
import io.github.malonetalk.enums.DatasourceTestStatus;
import io.github.malonetalk.enums.Status;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.infrastructure.datasource.DataSourceType;
import io.github.malonetalk.infrastructure.datasource.DynamicDataSourceManager;
import io.github.malonetalk.mapper.DatasourceMapper;
import io.github.malonetalk.model.converter.DatasourceConverter;
import io.github.malonetalk.model.dto.DatasourceDto;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.service.datasource.DatasourceQueryService;
import io.github.malonetalk.service.datasource.DatasourceService;
import io.github.malonetalk.service.datasource.JdbcDriverQueryService;
import java.sql.SQLException;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class DatasourceServiceImpl implements DatasourceService {

    private final DatasourceMapper dataSourceMapper;
    private final DynamicDataSourceManager dynamicDataSourceManager;
    private final DatasourceConverter converter;
    private final JdbcDriverQueryService jdbcDrivers;

    /** 写操作复用基础查询，不让只读调用方依赖连接管理和写入流程。 */
    private final DatasourceQueryService queries;

    @Override
    public void save(DatasourceDto request) {
        DataSourceType type = requireDatasourceType(request.type());
        validateDriverAndUrl(request, type);
        DatasourcePo datasource = converter.toPo(request);
        datasource.setType(type.getCode());
        datasource.setSourceType(DatasourceSourceType.DATABASE.name());
        datasource.setStatus(Status.INACTIVE.getCode());
        try {
            if (!dynamicDataSourceManager.testConnection(datasource)) {
                throw BusinessErrorBuilder.forType(ErrorType.DATASOURCE_CONNECTION_FAILED)
                        .message("连接验证失败，请检查数据库是否可用")
                        .toException();
            }
        } catch (BusinessException e) {
            throw e;
        } catch (SQLException | RuntimeException e) {
            throw BusinessErrorBuilder.forType(ErrorType.DATASOURCE_CONNECTION_FAILED)
                    .message("连接失败，请检查地址、端口、数据库名、账号密码及网络")
                    .cause(e)
                    .toException();
        }
        datasource.setTestStatus(DatasourceTestStatus.SUCCESS.name());
        requireOperationSuccess(
                dataSourceMapper.insert(datasource), "Failed to save the datasource.");
    }

    @Override
    public void update(Integer id, DatasourceDto request) {
        DataSourceType type = requireDatasourceType(request.type());
        validateDriverAndUrl(request, type);
        DatasourcePo datasource = queries.requireById(id);
        requireEditable(datasource);
        converter.update(request, datasource);
        datasource.setType(type.getCode());
        // 与旧接口保持一致：null 不覆盖已有字段，空密码表示继续使用原密码。
        Optional.ofNullable(request.password())
                .filter(password -> !password.isEmpty())
                .ifPresent(datasource::setPassword);
        datasource.setTestStatus(null);
        requireOperationSuccess(
                dataSourceMapper.update(
                        datasource,
                        Wrappers.<DatasourcePo>lambdaUpdate()
                                .eq(DatasourcePo::getId, id)
                                .set(DatasourcePo::getTestStatus, null)),
                "Failed to update the datasource.");
        dynamicDataSourceManager.removeDataSource(id);
    }

    @Override
    public void deleteById(Integer id) {
        requireEditable(queries.requireById(id));
        requireOperationSuccess(
                dataSourceMapper.deleteById(id), "Failed to delete the datasource.");
        dynamicDataSourceManager.removeDataSource(id);
    }

    @Override
    public void updateTestStatus(Integer id, DatasourceTestStatus status) {
        DatasourcePo update = new DatasourcePo();
        update.setId(id);
        update.setTestStatus(status.name());
        requireOperationSuccess(
                dataSourceMapper.updateById(update), "Failed to update datasource test status.");
    }

    @Override
    public void updateStatus(Integer id, Status status) {
        queries.requireById(id);
        DatasourcePo datasource = new DatasourcePo();
        datasource.setId(id);
        datasource.setStatus(status.getCode());
        requireOperationSuccess(
                dataSourceMapper.updateById(datasource), "Failed to update datasource status.");
    }

    private DataSourceType requireDatasourceType(String type) {
        return DataSourceType.fromCode(type)
                .orElseThrow(
                        () ->
                                BusinessErrorBuilder.forType(ErrorType.UNSUPPORTED_DATASOURCE_TYPE)
                                        .message("Unsupported datasource type: " + type)
                                        .toException());
    }

    private void validateDriverAndUrl(DatasourceDto request, DataSourceType type) {
        if ((type == DataSourceType.CUSTOM || type == DataSourceType.SQLITE)
                && (request.connectionUrl() == null || request.connectionUrl().isBlank())) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("自定义或 SQLite 数据源必须填写 connectionUrl")
                    .toException();
        }
        if (request.driverId() == null) {
            throw BusinessErrorBuilder.forType(ErrorType.JDBC_DRIVER_NOT_FOUND)
                    .message("请选择已安装的 JDBC 驱动")
                    .toException();
        }
        if (jdbcDrivers.findReadyById(request.driverId()).isEmpty()) {
            throw BusinessErrorBuilder.forType(ErrorType.JDBC_DRIVER_NOT_FOUND)
                    .message("所选 JDBC 驱动不存在或尚未就绪")
                    .toException();
        }
    }

    private void requireEditable(DatasourcePo datasource) {
        if (DatasourceSourceType.CSV.name().equals(datasource.getSourceType())) {
            throw BusinessErrorBuilder.forType(ErrorType.CSV_DATASOURCE_MANAGED)
                    .message("CSV 托管数据源的连接由管理员配置，不能修改或删除。")
                    .toException();
        }
    }

    private void requireOperationSuccess(int affectedRows, String message) {
        if (affectedRows == 0) {
            throw BusinessErrorBuilder.forType(ErrorType.OPERATION_FAILED)
                    .message(message)
                    .toException();
        }
    }
}
