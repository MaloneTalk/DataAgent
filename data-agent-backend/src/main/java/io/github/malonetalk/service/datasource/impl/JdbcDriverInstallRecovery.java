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
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.infrastructure.jdbc.driver.JdbcDriverArtifactStore;
import io.github.malonetalk.mapper.JdbcDriverArtifactMapper;
import io.github.malonetalk.mapper.JdbcDriverMapper;
import io.github.malonetalk.model.po.JdbcDriverArtifactPo;
import io.github.malonetalk.model.po.JdbcDriverPo;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** 服务启动时清理上次进程崩溃或重启前遗留的安装中状态。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JdbcDriverInstallRecovery implements ApplicationRunner {

    private final JdbcDriverMapper driverMapper;
    private final JdbcDriverArtifactMapper artifactMapper;
    private final JdbcDriverArtifactStore store;

    @Override
    public void run(ApplicationArguments args) {
        List<JdbcDriverPo> staleDrivers =
                driverMapper.selectList(
                        Wrappers.<JdbcDriverPo>lambdaQuery()
                                .eq(JdbcDriverPo::getStatus, JdbcDriverStatus.INSTALLING.name()));
        for (JdbcDriverPo driver : staleDrivers) {
            try {
                store.deleteDriverDirectory(driver.getId());
            } catch (Throwable error) {
                log.error(
                        "Failed to cleanup stale JDBC driver directory: driverId={}",
                        driver.getId(),
                        error);
            }
            try {
                artifactMapper.delete(
                        Wrappers.<JdbcDriverArtifactPo>lambdaQuery()
                                .eq(JdbcDriverArtifactPo::getDriverId, driver.getId()));
                JdbcDriverPo update = new JdbcDriverPo();
                update.setId(driver.getId());
                update.setStatus(JdbcDriverStatus.FAILED.name());
                update.setErrorCode(ErrorCode.JDBC_DRIVER_INSTALL_INTERRUPTED.name());
                update.setErrorMessage("服务重启导致 JDBC 驱动安装中断，请重试");
                driverMapper.updateById(update);
                log.warn("Marked stale JDBC driver install as failed: driverId={}", driver.getId());
            } catch (Throwable error) {
                log.error(
                        "Failed to mark stale JDBC driver install as failed: driverId={}",
                        driver.getId(),
                        error);
            }
        }
    }
}
