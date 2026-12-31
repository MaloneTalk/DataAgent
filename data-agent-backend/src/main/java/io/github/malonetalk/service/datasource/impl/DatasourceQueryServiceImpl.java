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

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.github.malonetalk.enums.DatasourceSourceType;
import io.github.malonetalk.enums.JdbcDriverStatus;
import io.github.malonetalk.enums.Status;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.infrastructure.datasource.BuiltinJdbcDriverRegistry;
import io.github.malonetalk.infrastructure.datasource.DataSourceType;
import io.github.malonetalk.mapper.DatasourceMapper;
import io.github.malonetalk.model.bo.BuiltinJdbcDriverBo;
import io.github.malonetalk.model.bo.DatasourceViewBo;
import io.github.malonetalk.model.bo.JdbcDriverBo;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.model.po.JdbcDriverPo;
import io.github.malonetalk.service.datasource.DatasourceQueryService;
import io.github.malonetalk.service.datasource.JdbcDriverQueryService;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** 数据源基础读取能力，不依赖连接管理或写操作；调用方负责选择需要的访问范围。 */
@Service
@RequiredArgsConstructor
public class DatasourceQueryServiceImpl implements DatasourceQueryService {
    private final DatasourceMapper dataSourceMapper;
    private final JdbcDriverQueryService jdbcDrivers;
    private final BuiltinJdbcDriverRegistry builtinDrivers;

    /** 将缺失数据源转为业务错误，供后续操作复用同一存在性约束。 */
    @Override
    public DatasourcePo requireById(Integer id) {
        return findById(id)
                .orElseThrow(
                        () ->
                                BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                                        .message("Datasource not found.")
                                        .toException());
    }

    @Override
    public List<DatasourcePo> findAll() {
        return dataSourceMapper.selectList(
                Wrappers.<DatasourcePo>lambdaQuery().orderByDesc(DatasourcePo::getCreateTime));
    }

    @Override
    public List<DatasourceViewBo> findAllViews() {
        Map<Integer, JdbcDriverPo> drivers =
                jdbcDrivers.findAll().stream()
                        .map(JdbcDriverBo::driver)
                        .filter(driver -> driver.getId() != null)
                        .collect(
                                Collectors.toMap(
                                        JdbcDriverPo::getId,
                                        Function.identity(),
                                        (first, second) -> first));
        return findAll().stream().map(datasource -> toView(datasource, drivers)).toList();
    }

    /** 允许查询不到记录，并用 Optional 向内部调用方表达缺失。 */
    @Override
    public Optional<DatasourcePo> findById(Integer id) {
        return Optional.ofNullable(id).map(dataSourceMapper::selectById);
    }

    @Override
    public List<DatasourcePo> findByStatus(String status) {
        return dataSourceMapper.selectList(
                Wrappers.<DatasourcePo>lambdaQuery()
                        .eq(DatasourcePo::getStatus, status)
                        .orderByDesc(DatasourcePo::getCreateTime));
    }

    /** 只返回候选范围中已启用的数据源；空集合绝不退化为全量查询。 */
    @Override
    public List<DatasourcePo> findActiveByIds(Collection<Integer> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return dataSourceMapper.selectList(
                Wrappers.<DatasourcePo>lambdaQuery()
                        .in(DatasourcePo::getId, ids)
                        .eq(DatasourcePo::getStatus, Status.ACTIVE.getCode()));
    }

    @Override
    public List<DatasourcePo> findByType(String type) {
        return dataSourceMapper.selectList(
                Wrappers.<DatasourcePo>lambdaQuery()
                        .eq(DatasourcePo::getType, type)
                        .orderByDesc(DatasourcePo::getCreateTime));
    }

    private DatasourceViewBo toView(DatasourcePo datasource, Map<Integer, JdbcDriverPo> drivers) {
        if (DatasourceSourceType.CSV.name().equals(datasource.getSourceType())) {
            return new DatasourceViewBo(datasource, DataSourceType.MYSQL.getDisplayName(), true);
        }
        Integer driverId = datasource.getDriverId();
        Optional<BuiltinJdbcDriverBo> builtin = builtinDrivers.findById(driverId);
        if (builtin.isPresent()) {
            return new DatasourceViewBo(datasource, builtin.get().name(), true);
        }
        if (driverId == null) {
            Optional<BuiltinJdbcDriverBo> defaultBuiltin =
                    DataSourceType.fromCode(datasource.getType())
                            .flatMap(builtinDrivers::findByTemplate);
            if (defaultBuiltin.isPresent()) {
                return new DatasourceViewBo(datasource, defaultBuiltin.get().name(), true);
            }
            return new DatasourceViewBo(datasource, null, false);
        }
        JdbcDriverPo driver = drivers.get(driverId);
        if (driver == null || !JdbcDriverStatus.READY.name().equals(driver.getStatus())) {
            return new DatasourceViewBo(datasource, null, false);
        }
        return new DatasourceViewBo(datasource, driver.getName(), true);
    }
}
