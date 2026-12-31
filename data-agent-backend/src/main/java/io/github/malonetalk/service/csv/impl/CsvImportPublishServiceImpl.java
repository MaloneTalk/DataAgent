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

import static io.github.malonetalk.enums.CsvImportStatus.READY;
import static io.github.malonetalk.enums.CsvImportStatus.SYNCING;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.infrastructure.datasource.SchemaReader;
import io.github.malonetalk.mapper.CsvImportMapper;
import io.github.malonetalk.model.bo.PhysicalTableInfo;
import io.github.malonetalk.model.bo.TableSyncSourceBo;
import io.github.malonetalk.model.converter.SemanticSyncConverter;
import io.github.malonetalk.model.po.CsvImportPo;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.service.csv.CsvImportPublishService;
import io.github.malonetalk.service.datasource.DatasourceWriteLockService;
import io.github.malonetalk.service.datasource.TableAvailabilityService;
import io.github.malonetalk.service.semantic.SemanticSyncApplyService;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CsvImportPublishServiceImpl implements CsvImportPublishService {
    private final CsvImportMapper imports;
    private final SchemaReader schemaReader;
    private final SemanticSyncApplyService semanticSync;
    private final SemanticSyncConverter converter;
    private final DatasourceWriteLockService datasourceLocks;
    private final TableAvailabilityService csvAccess;

    @Override
    public TableSyncSourceBo snapshot(CsvImportPo task, DatasourcePo datasource) {
        // Read the external database before opening the metadata publication transaction.
        csvAccess.requireImportTable(datasource, task);
        var columns =
                schemaReader.getTableSchema(
                        datasource,
                        new PhysicalTableInfo(task.getPhysicalTableName(), null, "TABLE"));
        if (columns.isEmpty())
            throw BusinessErrorBuilder.forType(ErrorType.CSV_SCHEMA_INVALID)
                    .message("导入表没有可同步的字段。")
                    .toException();
        return converter.toCsvTable(task, columns);
    }

    @Transactional
    @Override
    public void publish(CsvImportPo task, TableSyncSourceBo snapshot) {
        datasourceLocks.lock(task.getDatasourceId());
        Optional.ofNullable(
                        imports.selectOne(
                                Wrappers.<CsvImportPo>lambdaQuery()
                                        .eq(CsvImportPo::getId, task.getId())
                                        .last("FOR UPDATE")))
                .filter(
                        current ->
                                current.getStatus() == SYNCING
                                        && task.getAttemptId().equals(current.getAttemptId())
                                        && task.getPhysicalTableName()
                                                .equals(current.getPhysicalTableName()))
                .orElseThrow(
                        () ->
                                BusinessErrorBuilder.forType(ErrorType.CSV_TASK_STATE_CONFLICT)
                                        .message("CSV 任务状态已变化，请刷新后重试。")
                                        .toException());
        // Semantic metadata and READY become visible in one business-database transaction.
        semanticSync.applyTableSync(task.getDatasourceId(), List.of(snapshot), List.of());
        imports.update(
                Wrappers.<CsvImportPo>lambdaUpdate()
                        .eq(CsvImportPo::getId, task.getId())
                        .eq(CsvImportPo::getAttemptId, task.getAttemptId())
                        .set(CsvImportPo::getStatus, READY)
                        .set(CsvImportPo::getErrorMessage, ""));
    }
}
