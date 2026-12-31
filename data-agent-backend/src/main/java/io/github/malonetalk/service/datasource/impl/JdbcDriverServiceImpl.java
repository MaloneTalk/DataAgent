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
import io.github.malonetalk.annotation.OperationLog;
import io.github.malonetalk.enums.JdbcDriverSourceType;
import io.github.malonetalk.enums.JdbcDriverStatus;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.infrastructure.datasource.BuiltinJdbcDriverRegistry;
import io.github.malonetalk.infrastructure.jdbc.driver.JdbcDriverArtifactStore;
import io.github.malonetalk.infrastructure.jdbc.driver.JdbcDriverClassLoaderManager;
import io.github.malonetalk.mapper.DatasourceMapper;
import io.github.malonetalk.mapper.JdbcDriverArtifactMapper;
import io.github.malonetalk.mapper.JdbcDriverMapper;
import io.github.malonetalk.model.bo.BuiltinJdbcDriverBo;
import io.github.malonetalk.model.bo.JdbcDriverBo;
import io.github.malonetalk.model.dto.JdbcDriverClassDto;
import io.github.malonetalk.model.dto.JdbcDriverDto;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.model.po.JdbcDriverArtifactPo;
import io.github.malonetalk.model.po.JdbcDriverPo;
import io.github.malonetalk.service.datasource.JdbcDriverQueryService;
import io.github.malonetalk.service.datasource.JdbcDriverService;
import io.github.malonetalk.spi.lock.KeyedLock;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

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
    private final BuiltinJdbcDriverRegistry builtinDrivers;
    private final KeyedLock keyedLock;

    private static final String INSTALL_LOCK_KEY = "jdbc-driver.install";

    @Override
    @OperationLog(value = "jdbcDriver.install", resourceId = "#result.driver().id()")
    public JdbcDriverBo install(JdbcDriverDto request) {
        String[] parts = parseCoordinates(request.coordinates());
        String coordinates = String.join(":", parts);
        String requestedClass = trimToNull(request.driverClassName());
        InstallPlan plan =
                keyedLock.withLock(
                        INSTALL_LOCK_KEY, () -> prepareInstall(request, parts, requestedClass));
        if (plan.existing() != null) {
            return plan.existing();
        }
        JdbcDriverBo result = queries.requireById(plan.driverId());
        dispatcher.submit(plan.driverId(), coordinates, requestedClass, plan.sourceDriverId());
        return result;
    }

    /** 在锁内复用、重置或创建驱动记录，避免并发安装为同一坐标重复插入。 */
    private InstallPlan prepareInstall(
            JdbcDriverDto request, String[] parts, String requestedClass) {
        Integer driverId;
        Integer sourceDriverId = null;
        List<JdbcDriverPo> existing = queries.findByCoordinates(parts[0], parts[1], parts[2]);
        if (requestedClass != null) {
            Optional<JdbcDriverPo> sameClass =
                    existing.stream()
                            .filter(driver -> requestedClass.equals(driver.getDriverClassName()))
                            .findFirst();
            if (sameClass.isPresent()) {
                JdbcDriverPo driver = sameClass.get();
                if (!JdbcDriverStatus.FAILED.name().equals(driver.getStatus())) {
                    return new InstallPlan(queries.requireById(driver.getId()), null, null);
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
                return new InstallPlan(queries.requireById(active.get().getId()), null, null);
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
        return new InstallPlan(null, driverId, sourceDriverId);
    }

    private record InstallPlan(JdbcDriverBo existing, Integer driverId, Integer sourceDriverId) {}

    @Override
    @OperationLog(value = "jdbcDriver.upload", resourceId = "#result.driver().id()")
    public JdbcDriverBo upload(MultipartFile file, String name, String description) {
        String originalFileName = file == null ? null : file.getOriginalFilename();
        if (file == null
                || file.isEmpty()
                || originalFileName == null
                || originalFileName.isBlank()) {
            throw BusinessErrorBuilder.forType(ErrorType.JDBC_DRIVER_INVALID)
                    .message("请选择要上传的 JDBC 驱动 jar 或 zip 文件")
                    .toException();
        }
        if (originalFileName.length() > 255) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("驱动文件名不能超过 255 个字符")
                    .toException();
        }
        String lowerName = originalFileName.toLowerCase(Locale.ROOT);
        String extension;
        if (lowerName.endsWith(".jar")) {
            extension = "jar";
        } else if (lowerName.endsWith(".zip")) {
            extension = "zip";
        } else {
            throw BusinessErrorBuilder.forType(ErrorType.JDBC_DRIVER_INVALID)
                    .message("仅支持上传 .jar 或 .zip 格式的 JDBC 驱动包")
                    .toException();
        }
        if (name != null && name.trim().length() > 255) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("驱动名称不能超过 255 个字符")
                    .toException();
        }
        String baseName = originalFileName.substring(0, originalFileName.lastIndexOf('.'));
        JdbcDriverPo driver = new JdbcDriverPo();
        driver.setName(resolveName(name, baseName));
        driver.setSourceType(JdbcDriverSourceType.UPLOAD.name());
        driver.setOriginalFileName(originalFileName);
        driver.setStatus(JdbcDriverStatus.INSTALLING.name());
        driver.setDescription(description);
        driver.setStorageDir("pending");
        driverMapper.insert(driver);
        Integer driverId = driver.getId();
        try {
            Path target = store.uploadFilePath(driverId, extension);
            try (InputStream input = file.getInputStream()) {
                Files.copy(input, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException | RuntimeException e) {
            cleanupUploadFailure(driverId);
            if (e instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            throw BusinessErrorBuilder.forType(ErrorType.JDBC_DRIVER_STORAGE_FAILED)
                    .message("保存上传的 JDBC 驱动包失败")
                    .cause(e)
                    .toException();
        }
        JdbcDriverBo result = queries.requireById(driverId);
        dispatcher.submitUploaded(driverId);
        return result;
    }

    private void cleanupUploadFailure(Integer driverId) {
        classLoaderManager.close(driverId);
        driverMapper.deleteById(driverId);
        try {
            store.deleteDriverDirectory(driverId);
        } catch (RuntimeException cleanupError) {
            log.warn(
                    "Failed to cleanup uploaded JDBC driver files: driverId={}",
                    driverId,
                    cleanupError);
        }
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
        Optional<BuiltinJdbcDriverBo> builtin = builtinDrivers.findById(id);
        if (builtin.isPresent()) {
            throw BusinessErrorBuilder.forType(ErrorType.DATA_CONFLICT)
                    .message("内置 " + builtin.get().name() + " 驱动不能删除")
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
        driver.setSourceType(JdbcDriverSourceType.MAVEN.name());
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
