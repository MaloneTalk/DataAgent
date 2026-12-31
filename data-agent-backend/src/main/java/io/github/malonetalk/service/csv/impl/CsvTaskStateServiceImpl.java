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
import static io.github.malonetalk.enums.CsvImportStatus.QUEUED;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.github.malonetalk.enums.CsvImportStatus;
import io.github.malonetalk.mapper.CsvImportMapper;
import io.github.malonetalk.model.po.CsvImportPo;
import io.github.malonetalk.service.csv.CsvTaskStateService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** 工作线程与补偿任务共用的原子状态操作；旧 attempt 不能覆盖重试产生的新任务。 */
@Service
@RequiredArgsConstructor
public class CsvTaskStateServiceImpl implements CsvTaskStateService {
    private final CsvImportMapper imports;

    @Override
    public List<CsvImportPo> findDispatchCandidates(int datasourceId, int limit) {
        return imports.selectList(
                Wrappers.<CsvImportPo>lambdaQuery()
                        .eq(CsvImportPo::getDatasourceId, datasourceId)
                        .in(CsvImportPo::getStatus, QUEUED, DATA_READY)
                        .orderByAsc(CsvImportPo::getCreateTime)
                        .last("LIMIT " + limit));
    }

    /** 比较并交换状态；仅数据库更新成功后推进调用方持有的任务快照。 */
    @Override
    public boolean transition(CsvImportPo task, CsvImportStatus from, CsvImportStatus to) {
        int changed = imports.update(guarded(task, from).set(CsvImportPo::getStatus, to));
        if (changed == 1) task.setStatus(to);
        return changed == 1;
    }

    @Override
    public void recordProgress(CsvImportPo task, long rows) {
        int changed =
                imports.update(guarded(task, IMPORTING).set(CsvImportPo::getProcessedRows, rows));
        if (changed != 1) throw new IllegalStateException("Import was interrupted");
    }

    /** 行数与 DATA_READY 必须同一次写入，避免发布者读取未完成的数据阶段。 */
    @Override
    public boolean completeImport(CsvImportPo task, long rows) {
        int changed =
                imports.update(
                        guarded(task, IMPORTING)
                                .set(CsvImportPo::getRowCount, rows)
                                .set(CsvImportPo::getStatus, DATA_READY));
        if (changed != 1) return false;
        task.setRowCount(rows);
        task.setStatus(DATA_READY);
        return true;
    }

    /** 错误和状态一起落库；失败补偿由调用方在确认仍拥有该批次后执行。 */
    @Override
    public boolean recordFailure(CsvImportPo task, CsvImportStatus target, String message) {
        return imports.update(
                        guarded(task, task.getStatus())
                                .set(CsvImportPo::getStatus, target)
                                .set(
                                        CsvImportPo::getErrorMessage,
                                        message.substring(0, Math.min(500, message.length()))))
                == 1;
    }

    private LambdaUpdateWrapper<CsvImportPo> guarded(CsvImportPo task, CsvImportStatus expected) {
        return Wrappers.<CsvImportPo>lambdaUpdate()
                .eq(CsvImportPo::getId, task.getId())
                .eq(CsvImportPo::getAttemptId, task.getAttemptId())
                .eq(CsvImportPo::getStatus, expected);
    }
}
