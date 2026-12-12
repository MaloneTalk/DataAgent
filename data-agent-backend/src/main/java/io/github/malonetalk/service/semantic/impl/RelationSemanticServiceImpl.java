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
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.helper.semantic.JoinRelationHelper;
import io.github.malonetalk.helper.semantic.LogicalTableRelationHelper;
import io.github.malonetalk.mapper.ColumnSemanticInfoMapper;
import io.github.malonetalk.mapper.LogicalTableRelationMapper;
import io.github.malonetalk.mapper.TableInfoMapper;
import io.github.malonetalk.model.bo.DataPermissionScopeBo;
import io.github.malonetalk.model.bo.LogicalTableRelationResponse;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.converter.LogicalRelationConverter;
import io.github.malonetalk.model.dto.BindLogicalTableRelationRequest;
import io.github.malonetalk.model.dto.RelationSemanticPageQuery;
import io.github.malonetalk.model.dto.UpdateLogicalTableRelationEnabledRequest;
import io.github.malonetalk.model.dto.UpdateLogicalTableRelationRequest;
import io.github.malonetalk.model.po.LogicalTableRelation;
import io.github.malonetalk.model.po.TableInfo;
import io.github.malonetalk.service.datasource.DatasourceQueryService;
import io.github.malonetalk.service.datasource.DatasourceWriteLockService;
import io.github.malonetalk.service.permission.DataPermissionService;
import io.github.malonetalk.service.semantic.RelationSemanticService;
import io.github.malonetalk.service.semantic.RelationValidationService;
import io.github.malonetalk.utils.PageQueryUtils;
import io.github.malonetalk.utils.RequestAssertUtils;
import io.github.malonetalk.utils.SemanticUtils;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RelationSemanticServiceImpl implements RelationSemanticService {

    private final DatasourceQueryService datasourceService;
    private final DataPermissionService dataPermissions;
    private final TableInfoMapper tableInfoMapper;
    private final ColumnSemanticInfoMapper columnSemanticInfoMapper;
    private final LogicalTableRelationMapper logicalTableRelationMapper;
    private final LogicalTableRelationHelper logicalTableRelationHelper;
    private final LogicalRelationConverter relationConverter;
    private final DatasourceWriteLockService datasourceLocks;
    private final RelationValidationService validation;
    private final JoinRelationHelper joinPolicy;

    @Override
    public IPage<LogicalTableRelationResponse> getRelationPage(
            RelationSemanticPageQuery query, UserContextBo user) {
        requireDatasource(query.datasourceId());
        String normalizedTableName =
                SemanticUtils.normalizeObjectName(query.tableName(), "tableName");
        int pageNumber = PageQueryUtils.resolvePage(query.page());
        int pageSize = PageQueryUtils.resolvePageSize(query.pageSize());
        boolean sortDescending = SemanticUtils.isDescendingSort(query.sortOrder());
        IPage<LogicalTableRelation> page =
                logicalTableRelationMapper.selectPageByDatasourceIdAndSourceTable(
                        new Page<>(pageNumber, pageSize),
                        new RelationSemanticPageQuery(
                                query.datasourceId(),
                                normalizedTableName,
                                pageNumber,
                                pageSize,
                                SemanticUtils.trimToNull(query.keyword()),
                                query.enabled(),
                                query.sortOrder()),
                        sortDescending,
                        dataPermissions.roleScope(user).orElse(null));
        if (page.getTotal() == 0L) {
            return new Page<>(pageNumber, pageSize);
        }
        List<LogicalTableRelationResponse> items = toResponses(page.getRecords());
        return new Page<LogicalTableRelationResponse>(pageNumber, pageSize, page.getTotal())
                .setRecords(items);
    }

    @Transactional
    @Override
    public LogicalTableRelationResponse createRelationSemantic(
            String tableName, BindLogicalTableRelationRequest request, UserContextBo user) {
        datasourceLocks.lock(request.datasourceId());
        // Load CSV READY visibility only after taking the same lock as import deletion.
        var scope = dataPermissions.loadScope(user, request.datasourceId());
        LogicalTableRelation relation = relationConverter.toRelation(tableName, request);
        validation.validate(relation, scope);
        LocalDateTime now = LocalDateTime.now();
        relation.setCreateTime(now);
        relation.setUpdateTime(now);
        logicalTableRelationMapper.insert(relation);
        return toResponses(List.of(relation)).get(0);
    }

    @Transactional
    @Override
    public LogicalTableRelationResponse updateRelationSemantic(
            String tableName, UpdateLogicalTableRelationRequest request, UserContextBo user) {
        datasourceLocks.lock(request.datasourceId());
        var scope = dataPermissions.loadScope(user, request.datasourceId());
        LogicalTableRelation existing =
                requireRelation(request.datasourceId(), tableName, request.relationId(), scope);
        relationConverter.updateRelation(tableName, request, existing);
        validation.validate(existing, scope);
        existing.setUpdateTime(LocalDateTime.now());
        logicalTableRelationMapper.update(existing);
        return toResponses(List.of(existing)).get(0);
    }

    @Transactional
    @Override
    public boolean updateRelationSemanticEnabled(
            String tableName,
            UpdateLogicalTableRelationEnabledRequest request,
            UserContextBo user) {
        datasourceLocks.lock(request.datasourceId());
        RequestAssertUtils.requireNonNull(request.enabled(), "enabled cannot be null.");
        var scope = dataPermissions.loadScope(user, request.datasourceId());
        LogicalTableRelation relation =
                requireRelation(request.datasourceId(), tableName, request.relationId(), scope);
        if (Boolean.TRUE.equals(request.enabled())) {
            validation.validate(relation, scope);
        }
        return logicalTableRelationMapper.updateEnabled(
                        request.relationId(),
                        request.datasourceId(),
                        relation.getSourceTableId(),
                        request.enabled(),
                        LocalDateTime.now())
                > 0;
    }

    @Transactional
    @Override
    public boolean deleteRelationSemantic(
            Integer datasourceId, String tableName, Integer relationId, UserContextBo user) {
        requireDatasource(datasourceId);
        var scope = dataPermissions.loadScope(user, datasourceId);
        LogicalTableRelation relation = requireRelation(datasourceId, tableName, relationId, scope);
        return logicalTableRelationMapper.deleteById(
                        relationId, datasourceId, relation.getSourceTableId())
                > 0;
    }

    @Transactional
    @Override
    public int deleteRelationSemantics(
            Integer datasourceId, String tableName, List<Integer> relationIds, UserContextBo user) {
        requireDatasource(datasourceId);
        String normalizedTableName = SemanticUtils.normalizeObjectName(tableName, "tableName");
        if (relationIds == null || relationIds.isEmpty()) {
            return 0;
        }
        var scope = dataPermissions.loadScope(user, datasourceId);
        scope.requireTable(normalizedTableName);
        TableInfo sourceTable =
                Optional.ofNullable(
                                tableInfoMapper.selectByDatasourceIdAndTableName(
                                        datasourceId, normalizedTableName))
                        .orElseThrow(
                                () ->
                                        BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                                                .message("来源表尚未同步。")
                                                .toException());
        relationIds.forEach(id -> requireRelation(datasourceId, normalizedTableName, id, scope));
        int deleted =
                logicalTableRelationMapper.deleteByIdsAndSourceTable(
                        datasourceId, sourceTable.getId(), relationIds);
        if (deleted != relationIds.size()) {
            throw BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                    .message(
                            "Some logical relations do not exist or do not belong to source table "
                                    + normalizedTableName
                                    + ".")
                    .toException();
        }
        return deleted;
    }

    private List<LogicalTableRelationResponse> toResponses(List<LogicalTableRelation> relations) {
        if (relations.isEmpty()) return List.of();
        Integer datasourceId = relations.get(0).getDatasourceId();
        var names =
                relations.stream()
                        .flatMap(
                                relation ->
                                        Stream.of(
                                                relation.getSourceTableName(),
                                                relation.getTargetTableName()))
                        .distinct()
                        .toList();
        var tables =
                tableInfoMapper.selectByDatasourceIdAndTableNames(datasourceId, names).stream()
                        .collect(Collectors.toMap(TableInfo::getId, table -> table));
        Set<Integer> ids =
                relations.stream()
                        .flatMap(
                                relation ->
                                        Stream.of(
                                                relation.getSourceTableId(),
                                                relation.getTargetTableId()))
                        .collect(Collectors.toSet());
        var columns = columnSemanticInfoMapper.selectByDatasourceIdAndTableIds(datasourceId, ids);
        return relations.stream()
                .map(
                        relation ->
                                relationConverter.toResponse(
                                        relation, joinPolicy.status(relation, tables, columns)))
                .toList();
    }

    private void requireDatasource(Integer datasourceId) {
        RequestAssertUtils.requireNonNull(datasourceId, "datasourceId cannot be null.");
        if (datasourceService.findById(datasourceId).isEmpty()) {
            throw BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                    .message("Datasource does not exist: " + datasourceId)
                    .toException();
        }
    }

    private LogicalTableRelation requireRelation(
            Integer datasourceId,
            String tableName,
            Integer relationId,
            DataPermissionScopeBo scope) {
        RequestAssertUtils.requireNonNull(relationId, "relationId cannot be null.");
        String normalizedTableName = SemanticUtils.normalizeObjectName(tableName, "tableName");
        LogicalTableRelation relation = logicalTableRelationMapper.selectById(relationId);
        // selectById 已关联 table_info，直接用当前来源表名验证归属。
        if (relation == null
                || !datasourceId.equals(relation.getDatasourceId())
                || !normalizedTableName.equals(
                        SemanticUtils.normalizeObjectName(
                                relation.getSourceTableName(), "sourceTableName"))) {
            throw BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                    .message("Logical relation does not exist.")
                    .toException();
        }
        if (!logicalTableRelationHelper.isVisible(scope, relation)) {
            throw BusinessErrorBuilder.forType(ErrorType.FORBIDDEN).toException();
        }
        return relation;
    }
}
