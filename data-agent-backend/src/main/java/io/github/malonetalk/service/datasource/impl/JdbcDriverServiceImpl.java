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
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.model.po.JdbcDriverArtifactPo;
import io.github.malonetalk.model.po.JdbcDriverPo;
import io.github.malonetalk.service.datasource.JdbcDriverQueryService;
import io.github.malonetalk.service.datasource.JdbcDriverService;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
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
    private final JdbcDriverConverter converter;
    private final MavenJdbcDriverResolver resolver;
    private final JdbcDriverArtifactStore store;
    private final JdbcDriverInspector inspector;
    private final JdbcDriverClassLoaderManager classLoaderManager;

    @Override
    @OperationLog(value = "jdbcDriver.install", resourceId = "#result.driver().id()")
    public JdbcDriverBo install(JdbcDriverDto request) {
        String[] parts = parseCoordinates(request.coordinates());
        String groupId = parts[0];
        String artifactId = parts[1];
        String version = parts[2];
        var existing = queries.findReadyByCoordinates(groupId, artifactId, version);
        if (existing.isPresent()) {
            return queries.requireById(existing.get().getId());
        }
        JdbcDriverPo driver = new JdbcDriverPo();
        driver.setName(artifactId);
        driver.setGroupId(groupId);
        driver.setArtifactId(artifactId);
        driver.setVersion(version);
        driver.setStatus(JdbcDriverStatus.PENDING_CONFIRM.name());
        driver.setDescription(request.description());
        driver.setStorageDir("pending");
        driverMapper.insert(driver);
        Integer driverId = driver.getId();
        try {
            store.prepareLibDirectory(driverId);
            driver.setStorageDir(store.driverDirectory(driverId).toString());
            Path libDirectory = store.driverDirectory(driverId).resolve("lib");
            JdbcDriverResolutionBo resolution =
                    resolver.resolve(request.coordinates(), libDirectory);
            List<String> candidates = inspector.inspect(libDirectory);
            if (candidates.isEmpty()) {
                throw BusinessErrorBuilder.forType(ErrorType.JDBC_DRIVER_INVALID)
                        .message("该 Maven 坐标的 jar 中未找到 java.sql.Driver 实现")
                        .toException();
            }
            driver.setRepositoryUrl(resolution.repositoryUrl());
            driver.setCandidateDriverClasses(String.join(",", candidates));
            List<JdbcDriverArtifactPo> artifacts =
                    resolution.artifacts().stream()
                            .map(
                                    artifact -> {
                                        JdbcDriverArtifactPo po = converter.toArtifactPo(artifact);
                                        po.setDriverId(driverId);
                                        return po;
                                    })
                            .toList();
            if (!artifacts.isEmpty()) {
                artifactMapper.insert(artifacts);
            }
            if (candidates.size() == 1) {
                driver.setDriverClassName(candidates.get(0));
                driver.setStatus(JdbcDriverStatus.READY.name());
                store.writeDescriptor(
                        driverId,
                        candidates.get(0),
                        artifacts.stream().map(JdbcDriverArtifactPo::getFileName).toList());
            }
            driverMapper.updateById(driver);
            log.info(
                    "JDBC driver installed: driverId={}, coordinates={}, status={}, candidates={}",
                    driverId,
                    request.coordinates(),
                    driver.getStatus(),
                    candidates.size());
            return queries.requireById(driverId);
        } catch (RuntimeException e) {
            cleanupFailedInstall(driverId);
            throw e;
        }
    }

    @Override
    public JdbcDriverBo confirmDriverClass(Integer id, JdbcDriverClassDto request) {
        JdbcDriverBo current = queries.requireById(id);
        JdbcDriverPo driver = current.driver();
        List<String> candidates = parseCandidates(driver.getCandidateDriverClasses());
        if (candidates.isEmpty()) {
            candidates = inspector.inspect(store.driverDirectory(id).resolve("lib"));
        }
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
        queries.requireById(id);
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

    private String[] parseCoordinates(String coordinates) {
        String[] parts = coordinates == null ? new String[0] : coordinates.trim().split(":");
        if (parts.length != 3 || parts[0].isBlank() || parts[1].isBlank() || parts[2].isBlank()) {
            throw BusinessErrorBuilder.forType(ErrorType.JDBC_DRIVER_RESOLVE_FAILED)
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

    private void cleanupFailedInstall(Integer driverId) {
        try {
            classLoaderManager.close(driverId);
            artifactMapper.delete(
                    Wrappers.<JdbcDriverArtifactPo>lambdaQuery()
                            .eq(JdbcDriverArtifactPo::getDriverId, driverId));
            driverMapper.deleteById(driverId);
            store.deleteDriverDirectory(driverId);
        } catch (RuntimeException cleanupError) {
            log.error("Failed to cleanup JDBC driver install: driverId={}", driverId, cleanupError);
        }
    }
}
