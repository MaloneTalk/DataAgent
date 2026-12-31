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
import io.github.malonetalk.exception.ErrorResponse;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.exception.ExceptionResponseMapper;
import io.github.malonetalk.infrastructure.jdbc.driver.JdbcDriverArtifactStore;
import io.github.malonetalk.infrastructure.jdbc.driver.JdbcDriverClassLoaderManager;
import io.github.malonetalk.infrastructure.jdbc.driver.JdbcDriverInspector;
import io.github.malonetalk.infrastructure.jdbc.driver.JdbcDriverUploadExtractor;
import io.github.malonetalk.infrastructure.jdbc.driver.MavenJdbcDriverResolver;
import io.github.malonetalk.mapper.JdbcDriverArtifactMapper;
import io.github.malonetalk.mapper.JdbcDriverMapper;
import io.github.malonetalk.model.bo.JdbcDriverResolutionBo;
import io.github.malonetalk.model.converter.JdbcDriverConverter;
import io.github.malonetalk.model.po.JdbcDriverArtifactPo;
import io.github.malonetalk.model.po.JdbcDriverPo;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Component
@RequiredArgsConstructor
public class JdbcDriverInstallWorker {

    private final JdbcDriverMapper driverMapper;
    private final JdbcDriverArtifactMapper artifactMapper;
    private final JdbcDriverConverter converter;
    private final MavenJdbcDriverResolver resolver;
    private final JdbcDriverArtifactStore store;
    private final JdbcDriverInspector inspector;
    private final JdbcDriverUploadExtractor uploadExtractor;
    private final JdbcDriverClassLoaderManager classLoaderManager;
    private final ExceptionResponseMapper exceptionResponses;
    private final PlatformTransactionManager transactionManager;

    public void install(
            Integer driverId,
            String coordinates,
            String requestedDriverClassName,
            Integer sourceDriverId) {
        long startedAt = System.nanoTime();
        JdbcDriverPo driver = driverMapper.selectById(driverId);
        if (driver == null) {
            return;
        }
        try {
            if (sourceDriverId != null) {
                installFromExistingBundle(driver, sourceDriverId, requestedDriverClassName);
            } else {
                installFromRepository(driver, coordinates, requestedDriverClassName);
            }
            log.info(
                    "JDBC driver installed: driverId={}, coordinates={}, status={}, driverClass={},"
                            + " durationMs={}",
                    driverId,
                    coordinates,
                    driver.getStatus(),
                    driver.getDriverClassName(),
                    (System.nanoTime() - startedAt) / 1_000_000);
        } catch (Throwable error) {
            logFailure(driverId, error, startedAt);
            failInstallation(driverId, error);
        }
    }

    public void installUploaded(Integer driverId) {
        long startedAt = System.nanoTime();
        JdbcDriverPo driver = driverMapper.selectById(driverId);
        if (driver == null) {
            return;
        }
        try {
            installFromUpload(driver);
            log.info(
                    "Uploaded JDBC driver installed: driverId={}, fileName={}, status={},"
                            + " driverClass={}, durationMs={}",
                    driverId,
                    driver.getOriginalFileName(),
                    driver.getStatus(),
                    driver.getDriverClassName(),
                    (System.nanoTime() - startedAt) / 1_000_000);
        } catch (Throwable error) {
            logFailure(driverId, error, startedAt);
            failInstallation(driverId, error);
        }
    }

    public void markFailed(Integer driverId, Throwable error) {
        failInstallation(driverId, error);
    }

    private void installFromRepository(
            JdbcDriverPo driver, String coordinates, String requestedDriverClassName) {
        Integer driverId = driver.getId();
        store.deleteDriverDirectory(driverId);
        Path libDirectory = store.prepareLibDirectory(driverId);
        driver.setStorageDir(store.driverDirectory(driverId).toString());
        JdbcDriverResolutionBo resolution = resolver.resolve(coordinates, libDirectory);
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
        String selectedClass = requestedDriverClassName;
        if (selectedClass != null && !selectedClass.isBlank()) {
            if (!candidates.contains(selectedClass)) {
                throw BusinessErrorBuilder.forType(ErrorType.JDBC_DRIVER_CLASS_REQUIRED)
                        .message("指定的驱动类不在该坐标的候选列表中：" + selectedClass)
                        .toException();
            }
        } else if (candidates.size() == 1) {
            selectedClass = candidates.get(0);
        }
        if (selectedClass != null && !selectedClass.isBlank()) {
            driver.setDriverClassName(selectedClass);
            driver.setStatus(JdbcDriverStatus.READY.name());
            store.writeDescriptor(
                    driverId,
                    selectedClass,
                    artifacts.stream().map(JdbcDriverArtifactPo::getFileName).toList());
        } else {
            driver.setStatus(JdbcDriverStatus.PENDING_CONFIRM.name());
        }
        driver.setErrorCode(null);
        driver.setErrorMessage(null);
        persistSuccess(driver, artifacts);
    }

    private void installFromExistingBundle(
            JdbcDriverPo driver, Integer sourceDriverId, String requestedDriverClassName) {
        JdbcDriverPo source = driverMapper.selectById(sourceDriverId);
        if (source == null) {
            throw BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                    .message("Reusable JDBC driver bundle not found: " + sourceDriverId)
                    .toException();
        }
        List<String> candidates = parseCandidates(source.getCandidateDriverClasses());
        if (candidates.isEmpty() && source.getDriverClassName() != null) {
            candidates = List.of(source.getDriverClassName());
        }
        if (requestedDriverClassName == null
                || requestedDriverClassName.isBlank()
                || !candidates.contains(requestedDriverClassName)) {
            throw BusinessErrorBuilder.forType(ErrorType.JDBC_DRIVER_CLASS_REQUIRED)
                    .message("指定的驱动类不在该坐标的候选列表中")
                    .toException();
        }
        List<JdbcDriverArtifactPo> sourceArtifacts =
                artifactMapper.selectList(
                        Wrappers.<JdbcDriverArtifactPo>lambdaQuery()
                                .eq(JdbcDriverArtifactPo::getDriverId, sourceDriverId)
                                .orderByAsc(JdbcDriverArtifactPo::getFileName));
        if (sourceArtifacts.isEmpty()) {
            throw BusinessErrorBuilder.forType(ErrorType.JDBC_DRIVER_INVALID)
                    .message("已安装的同坐标驱动缺少依赖文件")
                    .toException();
        }
        Integer driverId = driver.getId();
        store.deleteDriverDirectory(driverId);
        List<String> copiedFiles =
                store.copyLibFiles(
                        sourceDriverId,
                        driverId,
                        sourceArtifacts.stream().map(JdbcDriverArtifactPo::getFileName).toList());
        driver.setStorageDir(store.driverDirectory(driverId).toString());
        driver.setRepositoryUrl(source.getRepositoryUrl());
        driver.setCandidateDriverClasses(source.getCandidateDriverClasses());
        driver.setDriverClassName(requestedDriverClassName);
        driver.setStatus(JdbcDriverStatus.READY.name());
        driver.setErrorCode(null);
        driver.setErrorMessage(null);
        store.writeDescriptor(driverId, requestedDriverClassName, copiedFiles);
        List<JdbcDriverArtifactPo> artifacts =
                sourceArtifacts.stream()
                        .map(
                                artifact -> {
                                    JdbcDriverArtifactPo copy =
                                            converter.toArtifactPo(
                                                    converter.toArtifactBo(artifact));
                                    copy.setDriverId(driverId);
                                    return copy;
                                })
                        .toList();
        persistSuccess(driver, artifacts);
    }

    private void installFromUpload(JdbcDriverPo driver) {
        Integer driverId = driver.getId();
        String originalFileName = driver.getOriginalFileName();
        String lower =
                originalFileName == null ? "" : originalFileName.toLowerCase(java.util.Locale.ROOT);
        String extension = lower.endsWith(".zip") ? "zip" : "jar";
        Path uploadFile = store.uploadFilePath(driverId, extension);
        if (!java.nio.file.Files.isRegularFile(uploadFile)) {
            throw BusinessErrorBuilder.forType(ErrorType.JDBC_DRIVER_INVALID)
                    .message("上传的 JDBC 驱动包文件不存在")
                    .toException();
        }
        Path libDirectory = store.prepareLibDirectory(driverId);
        driver.setStorageDir(store.driverDirectory(driverId).toString());
        List<io.github.malonetalk.model.bo.JdbcDriverArtifactBo> extracted =
                uploadExtractor.extract(uploadFile, originalFileName, libDirectory);
        List<String> candidates = inspector.inspect(libDirectory);
        if (candidates.isEmpty()) {
            throw BusinessErrorBuilder.forType(ErrorType.JDBC_DRIVER_INVALID)
                    .message("上传的驱动包中未找到 java.sql.Driver 实现")
                    .toException();
        }
        driver.setRepositoryUrl(null);
        driver.setCandidateDriverClasses(String.join(",", candidates));
        List<JdbcDriverArtifactPo> artifacts =
                extracted.stream()
                        .map(
                                artifact -> {
                                    JdbcDriverArtifactPo po = converter.toArtifactPo(artifact);
                                    po.setDriverId(driverId);
                                    return po;
                                })
                        .toList();
        if (candidates.size() == 1) {
            String selectedClass = candidates.get(0);
            driver.setDriverClassName(selectedClass);
            driver.setStatus(JdbcDriverStatus.READY.name());
            store.writeDescriptor(
                    driverId,
                    selectedClass,
                    artifacts.stream().map(JdbcDriverArtifactPo::getFileName).toList());
        } else {
            driver.setStatus(JdbcDriverStatus.PENDING_CONFIRM.name());
        }
        driver.setErrorCode(null);
        driver.setErrorMessage(null);
        persistSuccess(driver, artifacts);
        try {
            store.deleteUploadDirectory(driverId);
        } catch (Throwable cleanupError) {
            log.warn(
                    "Failed to delete uploaded JDBC driver source file: driverId={}",
                    driverId,
                    cleanupError);
        }
    }

    private void persistSuccess(JdbcDriverPo driver, List<JdbcDriverArtifactPo> artifacts) {
        new TransactionTemplate(transactionManager)
                .executeWithoutResult(
                        status -> {
                            if (!artifacts.isEmpty()) {
                                artifactMapper.insert(artifacts);
                            }
                            int updated =
                                    driverMapper.update(
                                            driver,
                                            Wrappers.<JdbcDriverPo>lambdaUpdate()
                                                    .eq(JdbcDriverPo::getId, driver.getId())
                                                    .set(JdbcDriverPo::getErrorCode, null)
                                                    .set(JdbcDriverPo::getErrorMessage, null));
                            if (updated == 0) {
                                throw BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                                        .message("JDBC driver record disappeared during install.")
                                        .toException();
                            }
                        });
    }

    private void failInstallation(Integer driverId, Throwable error) {
        classLoaderManager.close(driverId);
        try {
            store.deleteDriverDirectory(driverId);
        } catch (Throwable cleanupError) {
            log.error(
                    "Failed to cleanup JDBC driver directory: driverId={}", driverId, cleanupError);
        }
        ErrorResponse response = exceptionResponses.resolve(error);
        try {
            new TransactionTemplate(transactionManager)
                    .executeWithoutResult(
                            status -> {
                                artifactMapper.delete(
                                        Wrappers.<JdbcDriverArtifactPo>lambdaQuery()
                                                .eq(JdbcDriverArtifactPo::getDriverId, driverId));
                                JdbcDriverPo update = new JdbcDriverPo();
                                update.setId(driverId);
                                update.setStatus(JdbcDriverStatus.FAILED.name());
                                update.setErrorCode(
                                        response.errorCode() == null
                                                ? null
                                                : response.errorCode().name());
                                update.setErrorMessage(response.message());
                                driverMapper.updateById(update);
                            });
        } catch (Throwable persistenceError) {
            log.error(
                    "Failed to record JDBC driver install failure: driverId={}",
                    driverId,
                    persistenceError);
        }
    }

    private void logFailure(Integer driverId, Throwable error, long startedAt) {
        exceptionResponses.logMapped(
                log,
                error,
                exceptionResponses.resolve(error),
                "operation=jdbcDriver.install driverId=%s durationMs=%s"
                        .formatted(driverId, (System.nanoTime() - startedAt) / 1_000_000));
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
}
