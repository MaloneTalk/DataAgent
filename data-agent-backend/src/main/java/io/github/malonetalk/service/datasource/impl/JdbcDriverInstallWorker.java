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
import io.github.malonetalk.exception.ErrorResponse;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.exception.ExceptionResponseMapper;
import io.github.malonetalk.infrastructure.jdbc.driver.JdbcDriverArtifactStore;
import io.github.malonetalk.infrastructure.jdbc.driver.JdbcDriverClassLoaderManager;
import io.github.malonetalk.infrastructure.jdbc.driver.JdbcDriverInspector;
import io.github.malonetalk.infrastructure.jdbc.driver.MavenJdbcDriverResolver;
import io.github.malonetalk.mapper.JdbcDriverArtifactMapper;
import io.github.malonetalk.mapper.JdbcDriverMapper;
import io.github.malonetalk.model.bo.JdbcDriverResolutionBo;
import io.github.malonetalk.model.converter.JdbcDriverConverter;
import io.github.malonetalk.model.po.JdbcDriverArtifactPo;
import io.github.malonetalk.model.po.JdbcDriverPo;
import java.nio.file.Path;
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
    private final JdbcDriverClassLoaderManager classLoaderManager;
    private final ExceptionResponseMapper exceptionResponses;
    private final PlatformTransactionManager transactionManager;

    public void install(Integer driverId, String coordinates) {
        long startedAt = System.nanoTime();
        JdbcDriverPo driver = driverMapper.selectById(driverId);
        if (driver == null) {
            return;
        }
        try {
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
            if (candidates.size() == 1) {
                driver.setDriverClassName(candidates.get(0));
                driver.setStatus(JdbcDriverStatus.READY.name());
                store.writeDescriptor(
                        driverId,
                        candidates.get(0),
                        artifacts.stream().map(JdbcDriverArtifactPo::getFileName).toList());
            } else {
                driver.setStatus(JdbcDriverStatus.PENDING_CONFIRM.name());
            }
            driver.setErrorCode(null);
            driver.setErrorMessage(null);
            persistSuccess(driver, artifacts);
            log.info(
                    "JDBC driver installed: driverId={}, coordinates={}, status={}, candidates={},"
                            + " durationMs={}",
                    driverId,
                    coordinates,
                    driver.getStatus(),
                    candidates.size(),
                    (System.nanoTime() - startedAt) / 1_000_000);
        } catch (Throwable error) {
            logFailure(driverId, error, startedAt);
            failInstallation(driverId, error);
        }
    }

    public void markFailed(Integer driverId, Throwable error) {
        failInstallation(driverId, error);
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
}
