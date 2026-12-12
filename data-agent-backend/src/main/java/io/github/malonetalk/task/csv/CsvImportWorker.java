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
package io.github.malonetalk.task.csv;

import static io.github.malonetalk.enums.CsvImportStatus.CLEANING;
import static io.github.malonetalk.enums.CsvImportStatus.DATA_READY;
import static io.github.malonetalk.enums.CsvImportStatus.IMPORTING;
import static io.github.malonetalk.enums.CsvImportStatus.QUEUED;
import static io.github.malonetalk.enums.CsvImportStatus.SYNC_FAILED;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.github.malonetalk.enums.CsvImportStatus;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.exception.ExceptionResponseMapper;
import io.github.malonetalk.mapper.CsvImportMapper;
import io.github.malonetalk.model.holder.UserContextHolder;
import io.github.malonetalk.model.po.CsvImportPo;
import io.github.malonetalk.properties.CsvImportProperties;
import io.github.malonetalk.service.csv.CsvImportCleanupService;
import io.github.malonetalk.service.csv.CsvImportExecutionService;
import io.github.malonetalk.service.csv.CsvTaskStateService;
import io.github.malonetalk.service.permission.PermissionService;
import io.github.malonetalk.utils.LogValueUtils;
import jakarta.annotation.Resource;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class CsvImportWorker {
    private final CsvImportProperties config;
    private final CsvImportMapper imports;
    private final CsvTaskStateService states;
    private final CsvImportExecutionService execution;
    private final CsvImportCleanupService cleanup;
    private final PermissionService permissions;
    private final UserContextHolder holder;
    private final ExceptionResponseMapper exceptionResponses;

    @Resource(name = "csvImportExecutor")
    private ThreadPoolTaskExecutor executor;

    @Scheduled(fixedDelay = 5000, initialDelay = 5000)
    public void dispatch() {
        if (config.getDatasourceId() <= 0) return;
        long startedAt = System.nanoTime();
        try {
            var tasks =
                    imports.selectList(
                            Wrappers.<CsvImportPo>lambdaQuery()
                                    .eq(CsvImportPo::getDatasourceId, config.getDatasourceId())
                                    .in(CsvImportPo::getStatus, QUEUED, DATA_READY)
                                    .orderByAsc(CsvImportPo::getCreateTime)
                                    .last("LIMIT " + executor.getMaxPoolSize()));
            for (CsvImportPo task : tasks) {
                if (executor.getActiveCount() >= executor.getMaxPoolSize()) break;
                try {
                    executor.execute(() -> run(task));
                } catch (TaskRejectedException ignored) {
                    break; // The durable queue is retried on the next poll.
                }
            }
        } catch (Exception error) {
            exceptionResponses.logMapped(
                    log,
                    error,
                    exceptionResponses.resolve(error),
                    "operation=csv.dispatch datasourceId=%s durationMs=%s"
                            .formatted(
                                    config.getDatasourceId(),
                                    (System.nanoTime() - startedAt) / 1_000_000));
        }
    }

    private void run(CsvImportPo task) {
        long startedAt = System.nanoTime();
        try {
            if (task.getStatus() == QUEUED) {
                if (!states.transition(task, QUEUED, IMPORTING)) return;
                log.info(
                        "operation=csv.claim taskId={} attemptId={} status=IMPORTING",
                        LogValueUtils.identifier(task.getId()),
                        LogValueUtils.identifier(task.getAttemptId()));
            }
            var user =
                    permissions.user(
                            Optional.ofNullable(task.getSubmittedBy())
                                    .orElseGet(() -> Math.toIntExact(task.getCreatorId())));
            holder.set(user);
            execution.execute(task, user);
        } catch (Exception e) {
            if (task.getStatus() == QUEUED) {
                logTaskFailure(task, "claim", e, startedAt);
                return;
            }
            try {
                fail(task, e, startedAt);
            } catch (Exception compensationError) {
                exceptionResponses.logMapped(
                        log,
                        compensationError,
                        BusinessErrorBuilder.forType(ErrorType.CSV_DELETE_FAILED).build(),
                        taskLogContext(task, "compensation", startedAt));
            }
        } finally {
            holder.clear();
        }
    }

    private void fail(CsvImportPo task, Exception error, long startedAt) {
        // Log the original cause before a status update or compensation can fail as well.
        logTaskFailure(task, "execution", error, startedAt);
        boolean importing = task.getStatus() == IMPORTING;
        String message;
        if (error instanceof BusinessException) message = error.getMessage();
        else if (importing) message = "CSV 解析或数据库写入失败，请检查文件格式、编码、字段类型和导入库连接。";
        else message = "语义同步失败，请检查分析账号的读取权限后重试同步。";
        CsvImportStatus target = importing ? CLEANING : SYNC_FAILED;
        boolean changed = states.recordFailure(task, target, message);
        if (changed) {
            log.info(
                    "operation=csv.record_failure taskId={} attemptId={} status={}",
                    LogValueUtils.identifier(task.getId()),
                    LogValueUtils.identifier(task.getAttemptId()),
                    target);
        }
        if (changed && target == CLEANING) {
            task.setStatus(CLEANING);
            cleanup.cleanupTable(task);
        } else if (!changed && task.getStatus() == IMPORTING) {
            cleanup.discardStaleTable(task);
        }
    }

    private void logTaskFailure(CsvImportPo task, String phase, Exception error, long startedAt) {
        exceptionResponses.logMapped(
                log,
                error,
                exceptionResponses.resolve(error),
                taskLogContext(task, phase, startedAt));
    }

    /** 用持久化任务和批次标识关联线程池日志，不假设上传请求的 trace 仍存在。 */
    private String taskLogContext(CsvImportPo task, String phase, long startedAt) {
        return "operation=csv.%s userId=%s taskId=%s attemptId=%s status=%s durationMs=%s"
                .formatted(
                        phase,
                        LogValueUtils.identifier(
                                Optional.ofNullable(task.getSubmittedBy())
                                        .map(String::valueOf)
                                        .orElseGet(() -> String.valueOf(task.getCreatorId()))),
                        LogValueUtils.identifier(task.getId()),
                        LogValueUtils.identifier(task.getAttemptId()),
                        task.getStatus(),
                        (System.nanoTime() - startedAt) / 1_000_000);
    }
}
