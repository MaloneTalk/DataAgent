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

import static io.github.malonetalk.enums.CsvImportStatus.CLEANING;
import static io.github.malonetalk.enums.CsvImportStatus.DELETING;
import static io.github.malonetalk.enums.CsvImportStatus.IMPORTING;
import static io.github.malonetalk.enums.CsvImportStatus.QUEUED;
import static io.github.malonetalk.enums.CsvImportStatus.SYNCING;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.mapper.CsvImportMapper;
import io.github.malonetalk.model.po.CsvImportPo;
import io.github.malonetalk.service.csv.CsvImportDeleteService;
import io.github.malonetalk.service.datasource.DatasourceWriteLockService;
import io.github.malonetalk.spi.TableDeletionParticipant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CsvImportDeleteServiceImpl implements CsvImportDeleteService {
    private final CsvImportMapper imports;
    // Spring orders participants: permission rows are removed before semantic metadata.
    private final List<TableDeletionParticipant> deletionParticipants;
    private final DatasourceWriteLockService datasourceLocks;

    /** Reserve deletion only after all domains accept it; external table/file cleanup follows. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    @Override
    public CsvImportPo begin(String id) {
        // Resolve the immutable datasource before locking; subsequent reads must see its winner.
        Integer datasourceId =
                Optional.ofNullable(imports.selectById(id))
                        .map(CsvImportPo::getDatasourceId)
                        .orElseThrow(
                                () ->
                                        BusinessErrorBuilder.forType(ErrorType.CSV_TASK_NOT_FOUND)
                                                .message("导入记录不存在。")
                                                .toException());
        datasourceLocks.lock(datasourceId);
        CsvImportPo task =
                Optional.ofNullable(
                                imports.selectOne(
                                        Wrappers.<CsvImportPo>lambdaQuery()
                                                .eq(CsvImportPo::getId, id)
                                                .last("FOR UPDATE")))
                        .orElseThrow(
                                () ->
                                        BusinessErrorBuilder.forType(ErrorType.CSV_TASK_NOT_FOUND)
                                                .message("导入记录不存在。")
                                                .toException());
        if (Set.of(QUEUED, IMPORTING, SYNCING, CLEANING, DELETING).contains(task.getStatus()))
            throw BusinessErrorBuilder.forType(ErrorType.CSV_TASK_OPERATION_NOT_ALLOWED)
                    .message("任务正在运行，请完成后再删除。")
                    .toException();
        deletionParticipants.forEach(
                participant ->
                        participant.requireUnreferenced(
                                task.getDatasourceId(), task.getPhysicalTableName()));
        // Return the locked pre-delete snapshot for physical-table cleanup.
        imports.update(
                Wrappers.<CsvImportPo>lambdaUpdate()
                        .eq(CsvImportPo::getId, id)
                        .set(CsvImportPo::getStatus, DELETING));
        return task;
    }

    /** Commit domain cleanup together after rechecking the reservation under the datasource lock. */
    @Transactional
    @Override
    public void finish(CsvImportPo task) {
        datasourceLocks.lock(task.getDatasourceId());
        Optional.ofNullable(
                        imports.selectOne(
                                Wrappers.<CsvImportPo>lambdaQuery()
                                        .eq(CsvImportPo::getId, task.getId())
                                        .last("FOR UPDATE")))
                .filter(current -> current.getStatus() == DELETING)
                .orElseThrow(
                        () ->
                                BusinessErrorBuilder.forType(ErrorType.CSV_TASK_STATE_CONFLICT)
                                        .message("删除任务状态已变化。")
                                        .toException());
        deletionParticipants.forEach(
                participant ->
                        participant.removeMetadata(
                                task.getDatasourceId(), task.getPhysicalTableName()));
        imports.deleteById(task.getId());
    }
}
