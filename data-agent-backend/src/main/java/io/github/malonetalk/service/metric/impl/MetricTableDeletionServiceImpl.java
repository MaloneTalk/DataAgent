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
package io.github.malonetalk.service.metric.impl;

import io.github.malonetalk.enums.MetricDefinitionType;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.mapper.MetricInfoMapper;
import io.github.malonetalk.service.metric.MetricTableDeletionService;
import io.github.malonetalk.service.metric.MetricTableReferenceService;
import io.github.malonetalk.service.semantic.SemanticMetadataQueryService;
import io.github.malonetalk.utils.SemanticUtils;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class MetricTableDeletionServiceImpl implements MetricTableDeletionService {
    private final SemanticMetadataQueryService metadata;
    private final MetricInfoMapper metrics;
    private final MetricTableReferenceService references;

    @Override
    public void requireUnreferenced(Integer datasourceId, String tableName) {
        var table = metadata.table(datasourceId, tableName);
        if (table.isEmpty()) return;
        var knownTables =
                metadata.tables(datasourceId).stream()
                        .map(row -> SemanticUtils.normalizeIdentifier(row.getTableName()))
                        .collect(Collectors.toSet());
        boolean referenced =
                metrics.selectByDatasource(datasourceId).stream()
                        .anyMatch(
                                metric ->
                                        metric.getSourceTableId() != null
                                                ? metric.getSourceTableId()
                                                        .equals(table.get().getId())
                                                : metric.getDefinitionType()
                                                                != MetricDefinitionType.FORMULA
                                                        && references.mayReference(
                                                                metric, tableName, knownTables));
        if (referenced)
            throw BusinessErrorBuilder.forType(ErrorType.CSV_TABLE_REFERENCED)
                    .message("该表存在指标引用，或数据源含无法确定归属的指标，请先调整指标口径。")
                    .toException();
    }
}
