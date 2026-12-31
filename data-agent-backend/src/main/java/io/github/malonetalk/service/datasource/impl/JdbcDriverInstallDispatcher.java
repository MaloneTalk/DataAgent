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

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class JdbcDriverInstallDispatcher {

    private final JdbcDriverInstallWorker worker;
    private final ThreadPoolTaskExecutor executor = createExecutor();

    public void submit(
            Integer driverId, String coordinates, String driverClassName, Integer sourceDriverId) {
        try {
            executor.execute(
                    () -> worker.install(driverId, coordinates, driverClassName, sourceDriverId));
        } catch (RuntimeException error) {
            log.warn("Failed to submit JDBC driver install task: driverId={}", driverId, error);
            worker.markFailed(driverId, error);
        }
    }

    public void submitUploaded(Integer driverId) {
        try {
            executor.execute(() -> worker.installUploaded(driverId));
        } catch (RuntimeException error) {
            log.warn("Failed to submit uploaded JDBC driver task: driverId={}", driverId, error);
            worker.markFailed(driverId, error);
        }
    }

    @PostConstruct
    void initializeExecutor() {
        executor.initialize();
    }

    @PreDestroy
    void shutdownExecutor() {
        executor.shutdown();
    }

    private static ThreadPoolTaskExecutor createExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(16);
        executor.setThreadNamePrefix("jdbc-driver-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        return executor;
    }
}
