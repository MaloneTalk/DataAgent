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

import io.github.malonetalk.enums.LogicalTableRelationType;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.helper.semantic.JoinRelationHelper;
import io.github.malonetalk.helper.semantic.SemanticAvailabilityHelper;
import io.github.malonetalk.mapper.LogicalTableRelationMapper;
import io.github.malonetalk.model.bo.DataPermissionScopeBo;
import io.github.malonetalk.model.bo.SemanticSearchBo.Schema;
import io.github.malonetalk.model.bo.TablePromptResponse;
import io.github.malonetalk.model.bo.TableRelationPromptResponse;
import io.github.malonetalk.model.converter.PromptConverter;
import io.github.malonetalk.model.converter.RelationColumnConverter;
import io.github.malonetalk.model.po.ColumnInfo;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.model.po.LogicalTableRelation;
import io.github.malonetalk.model.po.TableInfo;
import io.github.malonetalk.service.datasource.TableAvailabilityService;
import io.github.malonetalk.service.semantic.SemanticMergeService;
import io.github.malonetalk.service.semantic.SemanticMetadataQueryService;
import io.github.malonetalk.utils.SemanticUtils;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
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
    private final TableAvailabilityService csvAccess;

    @Override
    public List<TablePromptResponse> listVisibleTablesByDomains(
            DatasourcePo datasource, List<String> domains, DataPermissionScopeBo scope) {
        List<String> normalizedDomains = normalizeDomains(domains);
        var ready = csvAccess.readyFilter(datasource);
        // 找表只读取表摘要，不加载整库字段与关系。
        return semanticMetadata.tables(datasource.getId()).stream()
                .filter(SemanticAvailabilityHelper::isTableAvailable)
                .filter(t -> scope.canTable(t.getTableName()) && ready.test(t.getTableName()))
                .filter(
                        t ->
                                domainMatches(
                                        SemanticUtils.normalizeDomain(t.getDomain()),
                                        normalizedDomains))
                .map(t -> PromptConverter.mapTablePrompt(t, List.of()))
                .toList();
    }

    @Override
    public Schema getTableSchema(
            DatasourcePo datasource,
            String tableName,
            DataPermissionScopeBo scope,
            boolean includeRelations) {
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
        if (!SemanticAvailabilityHelper.hasPhysicalTable(semanticTable)) {
            throw BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                    .message(
                            "The physical table does not exist or is unavailable. Synchronize the"
                                    + " table schema and try again.")
                    .toException();
        }
        if (!Boolean.TRUE.equals(semanticTable.getIsVisible())) {
            throw BusinessErrorBuilder.forType(ErrorType.TABLE_HIDDEN).toException();
        }

        var outgoing =
                includeRelations
                        ? logicalTableRelationMapper
                                .selectByDatasourceIdAndSourceTableIds(
                                        datasource.getId(), Set.of(semanticTable.getId()))
                                .stream()
                                .filter(r -> Boolean.TRUE.equals(r.getIsEnabled()))
                                .filter(r -> scope.canTable(r.getTargetTableName()))
                                .toList()
                        : List.<LogicalTableRelation>of();
        var tables = relatedTables(datasource, semanticTable, outgoing, scope);
        // 主表和可读出向表一次批取，目标表字段只用于验证关系，不进入主表结构。
        var columns = semanticMetadata.columnsByTableIds(datasource.getId(), tables.keySet());
        if (columns.stream().noneMatch(c -> semanticTable.getId().equals(c.getTableId()))) {
            throw BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                    .message(
                            "No synced columns found for table "
                                    + normalizedTableName
                                    + ". Synchronize the table schema and try again.")
                    .toException();
        }
        var names = new HashMap<Integer, Set<String>>();
        var visible = new ArrayList<ColumnInfo>();
        for (var column : columns) {
            var table = tables.get(column.getTableId());
            if (table == null
                    || !SemanticAvailabilityHelper.isColumnAvailable(column)
                    || !scope.canColumn(table.getTableName(), column.getColumnName())) continue;
            names.computeIfAbsent(table.getId(), ignored -> new HashSet<>())
                    .add(
                            SemanticUtils.normalizeObjectName(
                                    column.getColumnName(), "Missing columnName."));
            if (semanticTable.getId().equals(table.getId())) visible.add(column);
        }
        // 组合键必须整组可用，不能让隐藏列导致剩余字段被误作唯一键。
        var keys = semanticTable.getBusinessKeyColumns();
        if (hasUnavailableColumn(names, semanticTable.getId(), keys)) keys = List.of();
        return PromptConverter.schema(
                visible, keys, filterVisibleLogicalRelations(outgoing, tables, names));
    }

    private Map<Integer, TableInfo> relatedTables(
            DatasourcePo datasource,
            TableInfo source,
            List<LogicalTableRelation> outgoing,
            DataPermissionScopeBo scope) {
        if (outgoing.isEmpty()) return Map.of(source.getId(), source);
        var targets =
                outgoing.stream().map(LogicalTableRelation::getTargetTableName).distinct().toList();
        var ready = csvAccess.readyFilter(datasource);
        var tables = new HashMap<Integer, TableInfo>();
        tables.put(source.getId(), source);
        for (var table : semanticMetadata.tables(datasource.getId(), targets)) {
            if (SemanticAvailabilityHelper.isTableAvailable(table)
                    && scope.canTable(table.getTableName())
                    && ready.test(table.getTableName())) tables.put(table.getId(), table);
        }
        return tables;
    }

    private List<TableRelationPromptResponse> filterVisibleLogicalRelations(
            List<LogicalTableRelation> logicalRelations,
            Map<Integer, TableInfo> tablesById,
            Map<Integer, Set<String>> availableColumnsByTableId) {
        List<TableRelationPromptResponse> visibleRelations = new ArrayList<>();
        for (LogicalTableRelation relation : logicalRelations) {
            if (!tablesById.containsKey(relation.getSourceTableId())
                    || !tablesById.containsKey(relation.getTargetTableId())
                    || joinPolicy.definitionProblem(relation).isPresent()) continue;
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
                    PromptConverter.mapRelationPrompt(
                            relation,
                            LogicalTableRelationType.fromCode(relation.getRelationType()),
                            sourceColumns,
                            targetColumns));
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
