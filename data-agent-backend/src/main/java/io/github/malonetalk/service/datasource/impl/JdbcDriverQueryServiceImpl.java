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
import io.github.malonetalk.enums.JdbcDriverStatus;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.infrastructure.datasource.DataSourceType;
import io.github.malonetalk.mapper.JdbcDriverArtifactMapper;
import io.github.malonetalk.mapper.JdbcDriverMapper;
import io.github.malonetalk.model.bo.JdbcDriverBo;
import io.github.malonetalk.model.converter.JdbcDriverConverter;
import io.github.malonetalk.model.po.JdbcDriverArtifactPo;
import io.github.malonetalk.model.po.JdbcDriverPo;
import io.github.malonetalk.service.datasource.JdbcDriverQueryService;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class JdbcDriverQueryServiceImpl implements JdbcDriverQueryService {

    private final JdbcDriverMapper driverMapper;
    private final JdbcDriverArtifactMapper artifactMapper;
    private final JdbcDriverConverter converter;

    @Override
    public List<JdbcDriverBo> findAll() {
        List<JdbcDriverPo> drivers =
                driverMapper.selectList(
                        Wrappers.<JdbcDriverPo>lambdaQuery()
                                .orderByDesc(JdbcDriverPo::getCreateTime));
        List<JdbcDriverBo> result = new java.util.ArrayList<>();
        result.add(builtinMysqlDriver());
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
                                        templateCode(driver)))
                .forEach(result::add);
        return List.copyOf(result);
    }

    @Override
    public JdbcDriverBo requireById(Integer id) {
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
                templateCode(driver));
    }

    @Override
    public Optional<JdbcDriverPo> findReadyById(Integer id) {
        return Optional.ofNullable(id)
                .map(driverMapper::selectById)
                .filter(driver -> JdbcDriverStatus.READY.name().equals(driver.getStatus()));
    }

    @Override
    public Optional<JdbcDriverPo> findReadyByCoordinates(
            String groupId, String artifactId, String version) {
        return Optional.ofNullable(
                driverMapper.selectOne(
                        Wrappers.<JdbcDriverPo>lambdaQuery()
                                .eq(JdbcDriverPo::getGroupId, groupId)
                                .eq(JdbcDriverPo::getArtifactId, artifactId)
                                .eq(JdbcDriverPo::getVersion, version)
                                .eq(JdbcDriverPo::getStatus, JdbcDriverStatus.READY.name())
                                .last("LIMIT 1")));
    }

    @Override
    public Optional<JdbcDriverPo> findLatestByCoordinates(
            String groupId, String artifactId, String version) {
        return Optional.ofNullable(
                driverMapper.selectOne(
                        Wrappers.<JdbcDriverPo>lambdaQuery()
                                .eq(JdbcDriverPo::getGroupId, groupId)
                                .eq(JdbcDriverPo::getArtifactId, artifactId)
                                .eq(JdbcDriverPo::getVersion, version)
                                .orderByDesc(JdbcDriverPo::getId)
                                .last("LIMIT 1")));
    }

    @Override
    public DataSourceType resolveTemplate(Integer driverId) {
        if (driverId == null) {
            throw BusinessErrorBuilder.forType(ErrorType.JDBC_DRIVER_NOT_FOUND)
                    .message("请选择已安装的 JDBC 驱动")
                    .toException();
        }
        if (driverId == 0) {
            return DataSourceType.MYSQL;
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

    /** 始终返回内置 MySQL 驱动，保证默认驱动不会被已安装的其他驱动挤掉。 */
    private JdbcDriverBo builtinMysqlDriver() {
        JdbcDriverPo driver = new JdbcDriverPo();
        driver.setId(0);
        driver.setName("MySQL");
        driver.setGroupId("com.mysql");
        driver.setArtifactId("mysql-connector-j");
        driver.setVersion(mysqlVersion());
        driver.setDriverClassName("com.mysql.cj.jdbc.Driver");
        driver.setCandidateDriverClasses("com.mysql.cj.jdbc.Driver");
        driver.setStatus(JdbcDriverStatus.READY.name());
        driver.setDescription("后端内置 MySQL 驱动");
        return new JdbcDriverBo(driver, List.of(), templateCode(driver));
    }

    private String mysqlVersion() {
        try {
            Package driverPackage = Class.forName("com.mysql.cj.jdbc.Driver").getPackage();
            String version =
                    driverPackage == null ? null : driverPackage.getImplementationVersion();
            return version == null || version.isBlank() ? "built-in" : version;
        } catch (Throwable ignored) {
            return "built-in";
        }
    }

    private String templateCode(JdbcDriverPo driver) {
        return DataSourceType.fromDriverClassName(driver.getDriverClassName()).getCode();
    }
}
