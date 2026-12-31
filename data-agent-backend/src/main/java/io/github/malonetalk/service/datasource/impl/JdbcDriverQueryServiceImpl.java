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
import io.github.malonetalk.enums.JdbcDriverStatus;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.infrastructure.datasource.BuiltinJdbcDriverRegistry;
import io.github.malonetalk.infrastructure.datasource.DataSourceType;
import io.github.malonetalk.mapper.DatasourceMapper;
import io.github.malonetalk.mapper.JdbcDriverArtifactMapper;
import io.github.malonetalk.mapper.JdbcDriverMapper;
import io.github.malonetalk.model.bo.BuiltinJdbcDriverBo;
import io.github.malonetalk.model.bo.JdbcDriverBo;
import io.github.malonetalk.model.converter.JdbcDriverConverter;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.model.po.JdbcDriverArtifactPo;
import io.github.malonetalk.model.po.JdbcDriverPo;
import io.github.malonetalk.service.datasource.JdbcDriverQueryService;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class JdbcDriverQueryServiceImpl implements JdbcDriverQueryService {

    private final JdbcDriverMapper driverMapper;
    private final JdbcDriverArtifactMapper artifactMapper;
    private final DatasourceMapper datasourceMapper;
    private final JdbcDriverConverter converter;
    private final BuiltinJdbcDriverRegistry builtinDrivers;

    @Override
    public List<JdbcDriverBo> findAll() {
        Map<Integer, Long> usageCounts = usageCounts();
        List<JdbcDriverBo> result = new ArrayList<>();
        for (BuiltinJdbcDriverBo builtin : builtinDrivers.findAll()) {
            result.add(converter.toBo(builtin, usageCounts.getOrDefault(builtin.id(), 0L)));
        }
        List<JdbcDriverPo> drivers =
                driverMapper.selectList(
                        Wrappers.<JdbcDriverPo>lambdaQuery()
                                .orderByDesc(JdbcDriverPo::getCreateTime));
        if (drivers.isEmpty()) {
            return List.copyOf(result);
        }
        List<Integer> ids = drivers.stream().map(JdbcDriverPo::getId).toList();
        List<JdbcDriverArtifactPo> artifacts =
                artifactMapper.selectList(
                        Wrappers.<JdbcDriverArtifactPo>lambdaQuery()
                                .in(JdbcDriverArtifactPo::getDriverId, ids));
        drivers.stream()
                .map(
                        driver ->
                                new JdbcDriverBo(
                                        driver,
                                        artifacts.stream()
                                                .filter(a -> driver.getId().equals(a.getDriverId()))
                                                .map(converter::toArtifactBo)
                                                .toList(),
                                        templateCode(driver),
                                        usageCounts.getOrDefault(driver.getId(), 0L)))
                .forEach(result::add);
        return List.copyOf(result);
    }

    @Override
    public JdbcDriverBo requireById(Integer id) {
        Optional<BuiltinJdbcDriverBo> builtin = builtinDrivers.findById(id);
        if (builtin.isPresent()) {
            return converter.toBo(builtin.get(), usageCount(id));
        }
        JdbcDriverPo driver = driverMapper.selectById(id);
        if (driver == null) {
            throw BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                    .message("JDBC driver not found.")
                    .toException();
        }
        List<JdbcDriverArtifactPo> artifacts =
                artifactMapper.selectList(
                        Wrappers.<JdbcDriverArtifactPo>lambdaQuery()
                                .eq(JdbcDriverArtifactPo::getDriverId, id)
                                .orderByAsc(JdbcDriverArtifactPo::getFileName));
        return new JdbcDriverBo(
                driver,
                artifacts.stream().map(converter::toArtifactBo).toList(),
                templateCode(driver),
                usageCount(id));
    }

    @Override
    public Optional<JdbcDriverPo> findReadyById(Integer id) {
        return Optional.ofNullable(id)
                .map(driverMapper::selectById)
                .filter(driver -> JdbcDriverStatus.READY.name().equals(driver.getStatus()));
    }

    @Override
    public List<JdbcDriverPo> findByCoordinates(String groupId, String artifactId, String version) {
        List<JdbcDriverPo> result = new ArrayList<>();
        builtinDrivers.findByCoordinates(groupId, artifactId, version).stream()
                .map(converter::toPo)
                .forEach(result::add);
        result.addAll(
                driverMapper.selectList(
                        Wrappers.<JdbcDriverPo>lambdaQuery()
                                .eq(JdbcDriverPo::getGroupId, groupId)
                                .eq(JdbcDriverPo::getArtifactId, artifactId)
                                .eq(JdbcDriverPo::getVersion, version)
                                .orderByDesc(JdbcDriverPo::getId)));
        return result;
    }

    @Override
    public DataSourceType resolveTemplate(Integer driverId) {
        if (driverId == null) {
            throw BusinessErrorBuilder.forType(ErrorType.JDBC_DRIVER_NOT_FOUND)
                    .message("请选择已安装的 JDBC 驱动")
                    .toException();
        }
        Optional<BuiltinJdbcDriverBo> builtin = builtinDrivers.findById(driverId);
        if (builtin.isPresent()) {
            return DataSourceType.fromCode(builtin.get().templateCode())
                    .orElse(DataSourceType.CUSTOM);
        }
        if (driverId < 0) {
            throw BusinessErrorBuilder.forType(ErrorType.JDBC_DRIVER_NOT_FOUND)
                    .message("所选 JDBC 驱动不存在或尚未就绪")
                    .toException();
        }
        JdbcDriverPo driver =
                findReadyById(driverId)
                        .orElseThrow(
                                () ->
                                        BusinessErrorBuilder.forType(
                                                        ErrorType.JDBC_DRIVER_NOT_FOUND)
                                                .message("所选 JDBC 驱动不存在或尚未就绪")
                                                .toException());
        return DataSourceType.fromDriverClassName(driver.getDriverClassName());
    }

    private Map<Integer, Long> usageCounts() {
        Map<Integer, Long> counts = new HashMap<>();
        // 旧数据源可不绑定驱动。仅投影空的 driver_id 时 MyBatis 会返回空对象。
        List<DatasourcePo> datasources =
                datasourceMapper.selectList(
                        Wrappers.<DatasourcePo>lambdaQuery()
                                .select(DatasourcePo::getDriverId)
                                .isNotNull(DatasourcePo::getDriverId));
        for (DatasourcePo datasource : datasources) {
            counts.merge(datasource.getDriverId(), 1L, Long::sum);
        }
        return counts;
    }

    private long usageCount(Integer driverId) {
        Long count =
                datasourceMapper.selectCount(
                        Wrappers.<DatasourcePo>lambdaQuery()
                                .eq(DatasourcePo::getDriverId, driverId));
        return count == null ? 0L : count;
    }

    private String templateCode(JdbcDriverPo driver) {
        return DataSourceType.fromDriverClassName(driver.getDriverClassName()).getCode();
    }
}
