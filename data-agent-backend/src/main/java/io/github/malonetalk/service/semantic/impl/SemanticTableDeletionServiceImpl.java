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
package io.github.malonetalk.service.semantic.impl;

import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.mapper.LogicalTableRelationMapper;
import io.github.malonetalk.mapper.TableInfoMapper;
import io.github.malonetalk.service.semantic.SemanticMetadataQueryService;
import io.github.malonetalk.service.semantic.SemanticTableDeletionService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;

@Service
@Order(100)
@RequiredArgsConstructor
public class SemanticTableDeletionServiceImpl implements SemanticTableDeletionService {
    private final SemanticMetadataQueryService metadata;
    private final LogicalTableRelationMapper relations;
    private final TableInfoMapper tables;

    @Override
    public void requireUnreferenced(Integer datasourceId, String tableName) {
        metadata.table(datasourceId, tableName)
                .ifPresent(
                        table -> {
                            boolean linked =
                                    relations.selectByDatasourceId(datasourceId).stream()
                                            .anyMatch(
                                                    relation ->
                                                            table.getId()
                                                                            .equals(
                                                                                    relation
                                                                                            .getSourceTableId())
                                                                    || table.getId()
                                                                            .equals(
                                                                                    relation
                                                                                            .getTargetTableId()));
                            if (linked)
                                throw BusinessErrorBuilder.forType(ErrorType.CSV_TABLE_REFERENCED)
                                        .message("该表仍有关联关系，请先删除关联关系。")
                                        .toException();
                        });
    }

    @Override
    public void removeMetadata(Integer datasourceId, String tableName) {
        tables.deleteImportedTable(datasourceId, tableName);
    }
}
