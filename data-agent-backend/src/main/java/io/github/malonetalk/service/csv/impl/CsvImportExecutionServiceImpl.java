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
package io.github.malonetalk.service.csv.impl;

import static io.github.malonetalk.enums.CsvImportStatus.DATA_READY;
import static io.github.malonetalk.enums.CsvImportStatus.IMPORTING;
import static io.github.malonetalk.enums.CsvImportStatus.READY;
import static io.github.malonetalk.enums.CsvImportStatus.SYNCING;
import static io.github.malonetalk.enums.PermissionEnum.DATA_CSV_IMPORT;
import static io.github.malonetalk.enums.PermissionEnum.SEMANTIC_TABLE_SYNC;

import io.github.malonetalk.annotation.RequirePermission;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.po.CsvImportPo;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.service.csv.CsvDatasourceService;
import io.github.malonetalk.service.csv.CsvImportCleanupService;
import io.github.malonetalk.service.csv.CsvImportExecutionService;
import io.github.malonetalk.service.csv.CsvImportPublishService;
import io.github.malonetalk.service.csv.CsvTableImportService;
import io.github.malonetalk.service.csv.CsvTaskStateService;
import io.github.malonetalk.utils.LogValueUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/** 固定功能权限在公共方法入口检查，批次状态和补偿规则仍由业务流程决定。 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CsvImportExecutionServiceImpl implements CsvImportExecutionService {
    private final CsvDatasourceService datasources;
    private final CsvTableImportService tables;
    private final CsvImportPublishService publisher;
    private final CsvTaskStateService states;
    private final CsvImportCleanupService cleanup;

    @Override
    @RequirePermission(
            value = {DATA_CSV_IMPORT, SEMANTIC_TABLE_SYNC},
            userId = "#actor.userId()")
    public void execute(CsvImportPo task, UserContextBo actor) throws Exception {
        long startedAt = System.nanoTime();
        var datasource = datasources.requireActive();
        if (task.getStatus() == IMPORTING && !importData(task, datasource)) return;
        if (publish(task, datasource)) {
            log.info(
                    "operation=csv.publish userId={} taskId={} attemptId={} status=READY"
                            + " outcome=completed durationMs={}",
                    actor.userId(),
                    LogValueUtils.identifier(task.getId()),
                    LogValueUtils.identifier(task.getAttemptId()),
                    (System.nanoTime() - startedAt) / 1_000_000);
        }
    }

    /** 写入物理表并登记总行数；失去批次所有权时只回收本批次表，不继续发布语义。 */
    private boolean importData(CsvImportPo task, DatasourcePo datasource) throws Exception {
        long count =
                tables.importTable(task, datasource, rows -> states.recordProgress(task, rows));
        if (states.completeImport(task, count)) {
            log.info(
                    "operation=csv.import taskId={} attemptId={} status=DATA_READY rows={}",
                    LogValueUtils.identifier(task.getId()),
                    LogValueUtils.identifier(task.getAttemptId()),
                    count);
            return true;
        }
        cleanup.discardStaleTable(task);
        return false;
    }

    /** 取得发布状态后同步语义元数据，成功后回收 CSV 暂存文件。 */
    private boolean publish(CsvImportPo task, DatasourcePo datasource) {
        if (!states.transition(task, DATA_READY, SYNCING)) return false;
        publisher.publish(task, publisher.snapshot(task, datasource));
        task.setStatus(READY);
        cleanup.removeFile(task);
        return true;
    }
}
