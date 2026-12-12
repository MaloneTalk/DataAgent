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

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.malonetalk.convertor.SemanticConverter;
import io.github.malonetalk.entity.ColumnInfo;
import io.github.malonetalk.entity.LogicalTableRelation;
import io.github.malonetalk.entity.TableInfo;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.helper.semantic.JoinRelationHelper;
import io.github.malonetalk.helper.semantic.LogicalTableRelationHelper;
import io.github.malonetalk.helper.semantic.SemanticAvailabilityHelper;
import io.github.malonetalk.mapper.LogicalTableRelationMapper;
import io.github.malonetalk.model.bo.DataPermissionScopeBo;
import io.github.malonetalk.model.bo.LogicalTableRelationResponse;
import io.github.malonetalk.model.bo.PageResponse;
import io.github.malonetalk.model.bo.RelationWorkspaceResponse;
import io.github.malonetalk.model.bo.RelationWorkspaceTableResponse;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.converter.LogicalRelationConverter;
import io.github.malonetalk.model.dto.RelationWorkspacePageQuery;
import io.github.malonetalk.model.dto.TableSemanticPageQuery;
import io.github.malonetalk.model.holder.UserContextHolder;
import io.github.malonetalk.service.datasource.DatasourceQueryService;
import io.github.malonetalk.service.permission.DataPermissionService;
import io.github.malonetalk.service.semantic.RelationWorkspaceService;
import io.github.malonetalk.service.semantic.SemanticMetadataQueryService;
import io.github.malonetalk.utils.RequestAssertUtils;
import io.github.malonetalk.utils.SemanticUtils;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class RelationWorkspaceServiceImpl implements RelationWorkspaceService {
    private final SemanticMetadataQueryService semanticMetadata;
    private final DatasourceQueryService datasourceService;
    private final DataPermissionService dataPermissions;
    private final UserContextHolder holder;
    private final LogicalTableRelationMapper logicalTableRelationMapper;
    private final LogicalTableRelationHelper logicalTableRelationHelper;
    private final SemanticConverter semanticConverter;
    private final LogicalRelationConverter relationConverter;
    private final JoinRelationHelper joinPolicy;

    @Override
    public RelationWorkspaceResponse getRelationWorkspace(RelationWorkspacePageQuery query) {
        RequestAssertUtils.requireNonNull(query.datasourceId(), "datasourceId cannot be null.");
        if (datasourceService.findById(query.datasourceId()).isEmpty()) {
            throw BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                    .message("Datasource does not exist: " + query.datasourceId())
                    .toException();
        }
        var user = holder.checkAndGet();
        int pageNumber = PageResponse.resolvePage(query.page());
        int pageSize = PageResponse.resolvePageSize(query.pageSize());
        IPage<TableInfo> page = loadTablePage(query, pageNumber, pageSize, user);
        if (page.getRecords().isEmpty()) {
            return new RelationWorkspaceResponse(
                    PageResponse.of(List.of(), page.getTotal(), pageNumber, pageSize), List.of());
        }

        Set<Integer> currentPageTableIds =
                page.getRecords().stream().map(TableInfo::getId).collect(Collectors.toSet());
        var scope = dataPermissions.loadScope(user, query.datasourceId());
        var metadata =
                semanticMetadata.columnsByTableIds(query.datasourceId(), currentPageTableIds);
        Map<Integer, List<ColumnInfo>> columnsByTableId =
                metadata.stream()
                        .filter(c -> scope.canColumn(c.getTableName(), c.getColumnName()))
                        .collect(Collectors.groupingBy(ColumnInfo::getTableId));
        List<LogicalTableRelation> relations =
                visibleRelations(query.datasourceId(), currentPageTableIds, scope);
        return new RelationWorkspaceResponse(
                PageResponse.of(
                        toNodes(page.getRecords(), columnsByTableId),
                        page.getTotal(),
                        pageNumber,
                        pageSize),
                toRelations(relations, page.getRecords(), metadata));
    }

    private IPage<TableInfo> loadTablePage(
            RelationWorkspacePageQuery query, int pageNumber, int pageSize, UserContextBo user) {
        return semanticMetadata.tablePage(
                new Page<>(pageNumber, pageSize),
                new TableSemanticPageQuery(
                        query.datasourceId(),
                        pageNumber,
                        pageSize,
                        SemanticUtils.trimToNull(query.keyword()),
                        query.sortOrder()),
                SemanticUtils.isDescendingSort(query.sortOrder()),
                dataPermissions.roleScope(user).orElse(null));
    }

    /** 两端均在本页，且在同一权限快照中可见的边才能进入画布。 */
    private List<LogicalTableRelation> visibleRelations(
            Integer datasourceId, Set<Integer> currentPageTableIds, DataPermissionScopeBo scope) {
        return logicalTableRelationMapper
                .selectByDatasourceIdAndSourceTableIds(datasourceId, currentPageTableIds)
                .stream()
                .filter(relation -> currentPageTableIds.contains(relation.getTargetTableId()))
                .filter(relation -> logicalTableRelationHelper.isVisible(scope, relation))
                .toList();
    }

    private List<RelationWorkspaceTableResponse> toNodes(
            List<TableInfo> tables, Map<Integer, List<ColumnInfo>> columnsByTableId) {
        return tables.stream()
                .map(
                        table ->
                                semanticConverter.toWorkspaceTable(
                                        table,
                                        columnsByTableId
                                                .getOrDefault(table.getId(), List.of())
                                                .stream()
                                                .map(
                                                        column ->
                                                                semanticConverter.toWorkspaceColumn(
                                                                        column,
                                                                        SemanticAvailabilityHelper
                                                                                .status(column)))
                                                .toList(),
                                        SemanticAvailabilityHelper.status(table)))
                .toList();
    }

    private List<LogicalTableRelationResponse> toRelations(
            List<LogicalTableRelation> relations,
            List<TableInfo> tables,
            List<ColumnInfo> metadata) {
        var tablesById =
                tables.stream().collect(Collectors.toMap(TableInfo::getId, table -> table));
        return relations.stream()
                .map(
                        relation ->
                                relationConverter.toResponse(
                                        relation,
                                        joinPolicy.status(relation, tablesById, metadata)))
                .toList();
    }
}
