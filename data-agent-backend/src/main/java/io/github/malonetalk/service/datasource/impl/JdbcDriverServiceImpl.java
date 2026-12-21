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
import io.github.malonetalk.annotation.OperationLog;
import io.github.malonetalk.enums.JdbcDriverStatus;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.infrastructure.datasource.BuiltinJdbcDriver;
import io.github.malonetalk.infrastructure.jdbc.driver.JdbcDriverArtifactStore;
import io.github.malonetalk.infrastructure.jdbc.driver.JdbcDriverClassLoaderManager;
import io.github.malonetalk.mapper.DatasourceMapper;
import io.github.malonetalk.mapper.JdbcDriverArtifactMapper;
import io.github.malonetalk.mapper.JdbcDriverMapper;
import io.github.malonetalk.model.bo.JdbcDriverBo;
import io.github.malonetalk.model.dto.JdbcDriverClassDto;
import io.github.malonetalk.model.dto.JdbcDriverDto;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.model.po.JdbcDriverArtifactPo;
import io.github.malonetalk.model.po.JdbcDriverPo;
import io.github.malonetalk.service.datasource.JdbcDriverQueryService;
import io.github.malonetalk.service.datasource.JdbcDriverService;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class JdbcDriverServiceImpl implements JdbcDriverService {

    private final JdbcDriverMapper driverMapper;
    private final JdbcDriverArtifactMapper artifactMapper;
    private final DatasourceMapper datasourceMapper;
    private final JdbcDriverQueryService queries;
    private final JdbcDriverArtifactStore store;
    private final JdbcDriverClassLoaderManager classLoaderManager;
    private final JdbcDriverInstallDispatcher dispatcher;

    private final Object installLock = new Object();

    @Override
    @OperationLog(value = "jdbcDriver.install", resourceId = "#result.driver().id()")
    public JdbcDriverBo install(JdbcDriverDto request) {
        String[] parts = parseCoordinates(request.coordinates());
        String coordinates = String.join(":", parts);
        String requestedClass = trimToNull(request.driverClassName());
        Integer driverId;
        Integer sourceDriverId = null;
        synchronized (installLock) {
            List<JdbcDriverPo> existing = queries.findByCoordinates(parts[0], parts[1], parts[2]);
            if (requestedClass != null) {
                Optional<JdbcDriverPo> sameClass =
                        existing.stream()
                                .filter(
                                        driver ->
                                                requestedClass.equals(driver.getDriverClassName()))
                                .findFirst();
                if (sameClass.isPresent()) {
                    JdbcDriverPo driver = sameClass.get();
                    if (!JdbcDriverStatus.FAILED.name().equals(driver.getStatus())) {
                        return queries.requireById(driver.getId());
                    }
                    sourceDriverId = findReusableSource(existing, driver.getId());
                    resetFailedDriver(driver, request, parts[1], requestedClass);
                    driverId = driver.getId();
                } else {
                    sourceDriverId = findReusableSource(existing, null);
                    driverId = insertDriver(request, parts, requestedClass);
                }
            } else {
                Optional<JdbcDriverPo> active =
                        existing.stream()
                                .filter(driver -> isActiveStatus(driver.getStatus()))
                                .findFirst();
                if (active.isPresent()) {
                    return queries.requireById(active.get().getId());
                }
                Optional<JdbcDriverPo> failed =
                        existing.stream()
                                .filter(
                                        driver ->
                                                JdbcDriverStatus.FAILED
                                                        .name()
                                                        .equals(driver.getStatus()))
                                .max(Comparator.comparing(JdbcDriverPo::getId));
                if (failed.isPresent()) {
                    resetFailedDriver(failed.get(), request, parts[1], null);
                    driverId = failed.get().getId();
                } else {
                    driverId = insertDriver(request, parts, null);
                }
            }
        }
        JdbcDriverBo result = queries.requireById(driverId);
        dispatcher.submit(driverId, coordinates, requestedClass, sourceDriverId);
        return result;
    }

    @Override
    public JdbcDriverBo confirmDriverClass(Integer id, JdbcDriverClassDto request) {
        JdbcDriverBo current = queries.requireById(id);
        JdbcDriverPo driver = current.driver();
        if (!JdbcDriverStatus.PENDING_CONFIRM.name().equals(driver.getStatus())) {
            throw BusinessErrorBuilder.forType(ErrorType.DATA_CONFLICT)
                    .message("驱动当前状态不允许确认驱动类")
                    .toException();
        }
        List<String> candidates = parseCandidates(driver.getCandidateDriverClasses());
        if (!candidates.contains(request.driverClassName())) {
            throw BusinessErrorBuilder.forType(ErrorType.JDBC_DRIVER_CLASS_REQUIRED)
                    .message("所选驱动类不在该驱动的候选列表中")
                    .toException();
        }
        List<String> jarNames =
                current.artifacts().stream()
                        .map(io.github.malonetalk.model.bo.JdbcDriverArtifactBo::fileName)
                        .toList();
        store.writeDescriptor(id, request.driverClassName(), jarNames);
        try {
            classLoaderManager.load(id);
        } catch (RuntimeException e) {
            classLoaderManager.close(id);
            store.deleteDescriptor(id);
            throw e;
        }
        driver.setDriverClassName(request.driverClassName());
        driver.setStatus(JdbcDriverStatus.READY.name());
        driverMapper.updateById(driver);
        log.info(
                "JDBC driver class confirmed: driverId={}, driverClass={}",
                id,
                request.driverClassName());
        return queries.requireById(id);
    }

    @Override
    @OperationLog(value = "jdbcDriver.delete", resourceId = "#id")
    public void deleteById(Integer id) {
        if (BuiltinJdbcDriver.isBuiltinId(id)) {
            throw BusinessErrorBuilder.forType(ErrorType.DATA_CONFLICT)
                    .message("内置 " + BuiltinJdbcDriver.NAME + " 驱动不能删除")
                    .toException();
        }
        JdbcDriverPo driver = queries.requireById(id).driver();
        if (JdbcDriverStatus.INSTALLING.name().equals(driver.getStatus())) {
            throw BusinessErrorBuilder.forType(ErrorType.DATA_CONFLICT)
                    .message("驱动正在安装中，请等待安装完成后再删除")
                    .toException();
        }
        Long references =
                datasourceMapper.selectCount(
                        Wrappers.<DatasourcePo>lambdaQuery().eq(DatasourcePo::getDriverId, id));
        if (references != null && references > 0) {
            throw BusinessErrorBuilder.forType(ErrorType.JDBC_DRIVER_IN_USE)
                    .message("该 JDBC 驱动仍被 " + references + " 个数据源使用")
                    .toException();
        }
        classLoaderManager.close(id);
        artifactMapper.delete(
                Wrappers.<JdbcDriverArtifactPo>lambdaQuery()
                        .eq(JdbcDriverArtifactPo::getDriverId, id));
        driverMapper.deleteById(id);
        store.deleteDriverDirectory(id);
        log.info("JDBC driver deleted: driverId={}", id);
    }

    private Integer insertDriver(JdbcDriverDto request, String[] parts, String requestedClass) {
        JdbcDriverPo driver = new JdbcDriverPo();
        driver.setName(resolveName(request.name(), parts[1]));
        driver.setGroupId(parts[0]);
        driver.setArtifactId(parts[1]);
        driver.setVersion(parts[2]);
        driver.setDriverClassName(requestedClass);
        driver.setStatus(JdbcDriverStatus.INSTALLING.name());
        driver.setDescription(request.description());
        driver.setStorageDir("pending");
        driverMapper.insert(driver);
        return driver.getId();
    }

    private void resetFailedDriver(
            JdbcDriverPo driver, JdbcDriverDto request, String artifactId, String requestedClass) {
        classLoaderManager.close(driver.getId());
        store.deleteDriverDirectory(driver.getId());
        artifactMapper.delete(
                Wrappers.<JdbcDriverArtifactPo>lambdaQuery()
                        .eq(JdbcDriverArtifactPo::getDriverId, driver.getId()));
        driverMapper.update(
                Wrappers.<JdbcDriverPo>lambdaUpdate()
                        .eq(JdbcDriverPo::getId, driver.getId())
                        .set(JdbcDriverPo::getName, resolveName(request.name(), artifactId))
                        .set(JdbcDriverPo::getDescription, request.description())
                        .set(JdbcDriverPo::getStatus, JdbcDriverStatus.INSTALLING.name())
                        .set(JdbcDriverPo::getDriverClassName, requestedClass)
                        .set(JdbcDriverPo::getRepositoryUrl, null)
                        .set(JdbcDriverPo::getCandidateDriverClasses, null)
                        .set(JdbcDriverPo::getErrorCode, null)
                        .set(JdbcDriverPo::getErrorMessage, null)
                        .set(JdbcDriverPo::getStorageDir, "pending"));
    }

    /** 优先复用同坐标下包含目标驱动类的已安装依赖，其次复用同坐标任意可用依赖包以便快速给出候选类错误。 */
    private Integer findReusableSource(List<JdbcDriverPo> existing, Integer excludeId) {
        return existing.stream()
                .filter(driver -> !driver.getId().equals(excludeId))
                .filter(
                        driver ->
                                JdbcDriverStatus.READY.name().equals(driver.getStatus())
                                        || JdbcDriverStatus.PENDING_CONFIRM
                                                .name()
                                                .equals(driver.getStatus()))
                .map(JdbcDriverPo::getId)
                .findFirst()
                .orElse(null);
    }

    private boolean isActiveStatus(String status) {
        return JdbcDriverStatus.INSTALLING.name().equals(status)
                || JdbcDriverStatus.PENDING_CONFIRM.name().equals(status)
                || JdbcDriverStatus.READY.name().equals(status);
    }

    private String[] parseCoordinates(String coordinates) {
        String[] parts = coordinates == null ? new String[0] : coordinates.trim().split(":");
        if (parts.length != 3 || parts[0].isBlank() || parts[1].isBlank() || parts[2].isBlank()) {
            throw BusinessErrorBuilder.forType(ErrorType.JDBC_DRIVER_COORDINATES_INVALID)
                    .message("Maven 坐标格式应为 groupId:artifactId:version")
                    .toException();
        }
        return parts;
    }

    private List<String> parseCandidates(String candidates) {
        if (candidates == null || candidates.isBlank()) {
            return List.of();
        }
        return Arrays.stream(candidates.split(","))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .toList();
    }

    private String resolveName(String name, String artifactId) {
        return name == null || name.isBlank() ? artifactId : name.trim();
    }

    private String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
