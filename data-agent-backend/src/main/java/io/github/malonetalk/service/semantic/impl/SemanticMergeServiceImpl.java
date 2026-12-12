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
package io.github.malonetalk.service.semantic.impl;

import io.github.malonetalk.common.SemanticConstants;
import io.github.malonetalk.convertor.PromptConverter;
import io.github.malonetalk.entity.ColumnInfo;
import io.github.malonetalk.entity.LogicalTableRelation;
import io.github.malonetalk.entity.TableInfo;
import io.github.malonetalk.enums.LogicalTableRelationType;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.helper.semantic.JoinRelationHelper;
import io.github.malonetalk.helper.semantic.SemanticAvailabilityHelper;
import io.github.malonetalk.mapper.LogicalTableRelationMapper;
import io.github.malonetalk.model.bo.ColumnPromptResponse;
import io.github.malonetalk.model.bo.TablePromptResponse;
import io.github.malonetalk.model.bo.TableRelationPromptResponse;
import io.github.malonetalk.model.converter.RelationColumnConverter;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.service.semantic.SemanticMergeService;
import io.github.malonetalk.service.semantic.SemanticMetadataQueryService;
import io.github.malonetalk.spi.TableAvailabilityPolicy;
import io.github.malonetalk.utils.SemanticUtils;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class SemanticMergeServiceImpl implements SemanticMergeService {
    private final SemanticMetadataQueryService semanticMetadata;

    private final LogicalTableRelationMapper logicalTableRelationMapper;
    private final RelationColumnConverter logicalTableRelationHelper;
    private final JoinRelationHelper joinPolicy;
    private final TableAvailabilityPolicy csvAccess;

    @Override
    public List<TablePromptResponse> listVisibleTablesByDomains(
            DatasourcePo datasource, List<String> domains) {
        List<String> normalizedDomains = normalizeDomains(domains);
        // 关系和列按 table_id 对齐；表名只用于最终提示词。
        var ready = csvAccess.readyFilter(datasource);
        List<TableInfo> tables =
                semanticMetadata.tables(datasource.getId()).stream()
                        .filter(table -> ready.test(table.getTableName()))
                        .toList();
        Map<Integer, TableInfo> tablesById = new HashMap<>();
        for (TableInfo table : tables) {
            tablesById.put(table.getId(), table);
        }
        Map<Integer, Set<String>> availableColumnsByTableId = new HashMap<>();
        for (ColumnInfo column : semanticMetadata.columns(datasource.getId())) {
            if (SemanticAvailabilityHelper.isColumnAvailable(column)) {
                availableColumnsByTableId
                        .computeIfAbsent(column.getTableId(), id -> new HashSet<>())
                        .add(
                                SemanticUtils.normalizeObjectName(
                                        column.getColumnName(), "Missing columnName."));
            }
        }
        Map<Integer, List<LogicalTableRelation>> relationsBySourceId =
                logicalTableRelationMapper.selectByDatasourceId(datasource.getId()).stream()
                        .collect(Collectors.groupingBy(LogicalTableRelation::getSourceTableId));

        return tables.stream()
                .filter(SemanticAvailabilityHelper::isTableAvailable)
                .filter(
                        table ->
                                domainMatches(
                                        SemanticUtils.normalizeDomain(table.getDomain()),
                                        normalizedDomains))
                .map(
                        table ->
                                PromptConverter.mapTablePrompt(
                                        table,
                                        filterVisibleLogicalRelations(
                                                relationsBySourceId.getOrDefault(
                                                        table.getId(), List.of()),
                                                tablesById,
                                                availableColumnsByTableId),
                                        hasUnavailableColumn(
                                                        availableColumnsByTableId,
                                                        table.getId(),
                                                        table.getBusinessKeyColumns())
                                                ? List.of()
                                                : table.getBusinessKeyColumns()))
                .filter(Objects::nonNull)
                .toList();
    }

    @Override
    public List<ColumnPromptResponse> getTableSchema(DatasourcePo datasource, String tableName) {
        csvAccess.requireReady(datasource, tableName);
        String normalizedTableName =
                SemanticUtils.normalizeObjectName(
                        tableName, "Missing tableName for merged table schema lookup.");

        TableInfo semanticTable =
                semanticMetadata
                        .table(datasource.getId(), normalizedTableName)
                        .orElseThrow(
                                () ->
                                        BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                                                .message("Table is not synchronized.")
                                                .toException());
        if (semanticTable == null || !SemanticAvailabilityHelper.hasPhysicalTable(semanticTable)) {
            throw BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                    .message(
                            "The physical table does not exist or is unavailable. Synchronize the"
                                    + " table schema and try again.")
                    .toException();
        }
        if (!Boolean.TRUE.equals(semanticTable.getIsVisible())) {
            throw BusinessErrorBuilder.forType(ErrorType.TABLE_HIDDEN).toException();
        }

        List<ColumnInfo> columns =
                semanticMetadata.columns(datasource.getId(), normalizedTableName);
        if (columns.isEmpty()) {
            throw BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                    .message(
                            "No synced columns found for table "
                                    + normalizedTableName
                                    + ". Synchronize the table schema and try again.")
                    .toException();
        }

        return columns.stream()
                .filter(SemanticAvailabilityHelper::isColumnAvailable)
                .map(PromptConverter::mapColumnPrompt)
                .filter(Objects::nonNull)
                .toList();
    }

    private List<TableRelationPromptResponse> filterVisibleLogicalRelations(
            List<LogicalTableRelation> logicalRelations,
            Map<Integer, TableInfo> tablesById,
            Map<Integer, Set<String>> availableColumnsByTableId) {
        List<TableRelationPromptResponse> visibleRelations = new ArrayList<>();
        for (LogicalTableRelation relation : logicalRelations) {
            if (!Boolean.TRUE.equals(relation.getIsEnabled())
                    || joinPolicy.definitionProblem(relation).isPresent()) {
                continue;
            }
            if (isUnavailableTable(tablesById.get(relation.getSourceTableId()))
                    || isUnavailableTable(tablesById.get(relation.getTargetTableId()))) {
                continue;
            }
            List<String> sourceColumns = parseRelationColumns(relation, true);
            List<String> targetColumns = parseRelationColumns(relation, false);
            if (sourceColumns == null || targetColumns == null) {
                continue;
            }
            if (hasUnavailableColumn(
                            availableColumnsByTableId, relation.getSourceTableId(), sourceColumns)
                    || hasUnavailableColumn(
                            availableColumnsByTableId,
                            relation.getTargetTableId(),
                            targetColumns)) {
                continue;
            }
            visibleRelations.add(
                    new TableRelationPromptResponse(
                            LogicalTableRelationType.fromCode(relation.getRelationType()),
                            SemanticConstants.RELATION_SOURCE_LOGICAL,
                            relation.getSourceTableName(),
                            sourceColumns,
                            relation.getTargetTableName(),
                            targetColumns,
                            relation.getDescription()));
        }
        return visibleRelations;
    }

    private boolean hasUnavailableColumn(
            Map<Integer, Set<String>> availableColumnsByTableId,
            Integer tableId,
            List<String> columnNames) {
        Set<String> availableColumns = availableColumnsByTableId.getOrDefault(tableId, Set.of());
        return columnNames.stream()
                .map(name -> SemanticUtils.normalizeObjectName(name, "Missing columnName."))
                .anyMatch(name -> !availableColumns.contains(name));
    }

    private boolean isUnavailableTable(TableInfo table) {
        return table == null || !SemanticAvailabilityHelper.isTableAvailable(table);
    }

    private List<String> parseRelationColumns(LogicalTableRelation relation, boolean source) {
        String fieldName = source ? "sourceColumnNames" : "targetColumnNames";
        String json =
                source ? relation.getSourceColumnNamesJson() : relation.getTargetColumnNamesJson();
        try {
            return logicalTableRelationHelper.fromJson(json, fieldName);
        } catch (BusinessException e) {
            log.warn(
                    "Skip relation id={}: invalid {} - {}",
                    relation.getId(),
                    fieldName,
                    e.getMessage());
            return null;
        }
    }

    private List<String> normalizeDomains(List<String> domains) {
        if (domains == null || domains.isEmpty()) {
            return List.of();
        }
        return domains.stream()
                .map(SemanticUtils::trimToNull)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
    }

    private boolean domainMatches(String domain, List<String> domains) {
        if (domains.isEmpty()) {
            return true;
        }
        return domains.stream().anyMatch(d -> d.equalsIgnoreCase(domain));
    }
}
