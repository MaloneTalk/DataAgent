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
package io.github.malonetalk.service.semantic.relation;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.malonetalk.convertor.SemanticConverter;
import io.github.malonetalk.dto.pagination.PageResponse;
import io.github.malonetalk.dto.semantic.BindLogicalTableRelationRequest;
import io.github.malonetalk.dto.semantic.LogicalTableRelationResponse;
import io.github.malonetalk.dto.semantic.RelationSemanticPageQuery;
import io.github.malonetalk.dto.semantic.UpdateLogicalTableRelationEnabledRequest;
import io.github.malonetalk.dto.semantic.UpdateLogicalTableRelationRequest;
import io.github.malonetalk.entity.LogicalTableRelation;
import io.github.malonetalk.entity.TableInfo;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.mapper.ColumnSemanticInfoMapper;
import io.github.malonetalk.mapper.LogicalTableRelationMapper;
import io.github.malonetalk.mapper.TableInfoMapper;
import io.github.malonetalk.model.bo.DataPermissionScopeBo;
import io.github.malonetalk.model.converter.LogicalRelationConverter;
import io.github.malonetalk.model.holder.UserContextHolder;
import io.github.malonetalk.service.DataPermissionService;
import io.github.malonetalk.service.DatasourceService;
import io.github.malonetalk.service.DatasourceWriteLockService;
import io.github.malonetalk.utils.RequestAssert;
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

    private final DatasourceService datasourceService;
    private final DataPermissionService dataPermissions;
    private final UserContextHolder holder;
    private final TableInfoMapper tableInfoMapper;
    private final ColumnSemanticInfoMapper columnSemanticInfoMapper;
    private final LogicalTableRelationMapper logicalTableRelationMapper;
    private final LogicalTableRelationHelper logicalTableRelationHelper;
    private final SemanticConverter semanticConverter;
    private final LogicalRelationConverter relationConverter;
    private final DatasourceWriteLockService datasourceLocks;
    private final RelationValidationService validation;
    private final JoinRelationPolicy joinPolicy;

    @Override
    public PageResponse<LogicalTableRelationResponse> getRelationPage(
            RelationSemanticPageQuery query) {
        requireDatasource(query.datasourceId());
        String normalizedTableName =
                SemanticUtils.normalizeObjectName(query.tableName(), "tableName");
        int pageNumber = PageResponse.resolvePage(query.page());
        int pageSize = PageResponse.resolvePageSize(query.pageSize());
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
                        dataPermissions.roleScope(holder.checkAndGet()).orElse(null));
        if (page.getTotal() == 0L) {
            return PageResponse.empty(pageNumber, pageSize);
        }
        List<LogicalTableRelationResponse> items = toResponses(page.getRecords());
        return PageResponse.of(items, page.getTotal(), pageNumber, pageSize);
    }

    @Override
    @Transactional
    public LogicalTableRelationResponse createRelationSemantic(
            String tableName, BindLogicalTableRelationRequest request) {
        datasourceLocks.lock(request.datasourceId());
        // Load CSV READY visibility only after taking the same lock as import deletion.
        var scope = dataPermissions.loadScope(holder.checkAndGet(), request.datasourceId());
        LogicalTableRelation relation = relationConverter.toRelation(tableName, request);
        validation.validate(relation, scope);
        LocalDateTime now = LocalDateTime.now();
        relation.setCreateTime(now);
        relation.setUpdateTime(now);
        logicalTableRelationMapper.insert(relation);
        return toResponses(List.of(relation)).get(0);
    }

    @Override
    @Transactional
    public LogicalTableRelationResponse updateRelationSemantic(
            String tableName, UpdateLogicalTableRelationRequest request) {
        datasourceLocks.lock(request.datasourceId());
        var scope = dataPermissions.loadScope(holder.checkAndGet(), request.datasourceId());
        LogicalTableRelation existing =
                requireRelation(request.datasourceId(), tableName, request.relationId(), scope);
        relationConverter.updateRelation(tableName, request, existing);
        validation.validate(existing, scope);
        existing.setUpdateTime(LocalDateTime.now());
        logicalTableRelationMapper.update(existing);
        return toResponses(List.of(existing)).get(0);
    }

    @Override
    @Transactional
    public boolean updateRelationSemanticEnabled(
            String tableName, UpdateLogicalTableRelationEnabledRequest request) {
        datasourceLocks.lock(request.datasourceId());
        RequestAssert.requireNonNull(request.enabled(), "enabled cannot be null.");
        var scope = dataPermissions.loadScope(holder.checkAndGet(), request.datasourceId());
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

    @Override
    @Transactional
    public boolean deleteRelationSemantic(
            Integer datasourceId, String tableName, Integer relationId) {
        requireDatasource(datasourceId);
        var scope = dataPermissions.loadScope(holder.checkAndGet(), datasourceId);
        LogicalTableRelation relation = requireRelation(datasourceId, tableName, relationId, scope);
        return logicalTableRelationMapper.deleteById(
                        relationId, datasourceId, relation.getSourceTableId())
                > 0;
    }

    @Override
    @Transactional
    public int deleteRelationSemantics(
            Integer datasourceId, String tableName, List<Integer> relationIds) {
        requireDatasource(datasourceId);
        String normalizedTableName = SemanticUtils.normalizeObjectName(tableName, "tableName");
        if (relationIds == null || relationIds.isEmpty()) {
            return 0;
        }
        var scope = dataPermissions.loadScope(holder.checkAndGet(), datasourceId);
        scope.requireTable(normalizedTableName);
        TableInfo sourceTable =
                Optional.ofNullable(
                                tableInfoMapper.selectByDatasourceIdAndTableName(
                                        datasourceId, normalizedTableName))
                        .orElseThrow(
                                () ->
                                        BusinessException.of(
                                                ErrorCode.RESOURCE_NOT_FOUND, "来源表尚未同步。"));
        relationIds.forEach(id -> requireRelation(datasourceId, normalizedTableName, id, scope));
        int deleted =
                logicalTableRelationMapper.deleteByIdsAndSourceTable(
                        datasourceId, sourceTable.getId(), relationIds);
        if (deleted != relationIds.size()) {
            throw BusinessException.of(
                    ErrorCode.RESOURCE_NOT_FOUND,
                    "Some logical relations do not exist or do not belong to source table "
                            + normalizedTableName
                            + ".");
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
                                semanticConverter.toResponse(relation, tables, columns, joinPolicy))
                .toList();
    }

    private void requireDatasource(Integer datasourceId) {
        RequestAssert.requireNonNull(datasourceId, "datasourceId cannot be null.");
        if (datasourceService.findById(datasourceId).isEmpty()) {
            throw BusinessException.of(
                    ErrorCode.RESOURCE_NOT_FOUND, "Datasource does not exist: " + datasourceId);
        }
    }

    private LogicalTableRelation requireRelation(
            Integer datasourceId,
            String tableName,
            Integer relationId,
            DataPermissionScopeBo scope) {
        RequestAssert.requireNonNull(relationId, "relationId cannot be null.");
        String normalizedTableName = SemanticUtils.normalizeObjectName(tableName, "tableName");
        LogicalTableRelation relation = logicalTableRelationMapper.selectById(relationId);
        // selectById 已关联 table_info，直接用当前来源表名验证归属。
        if (relation == null
                || !datasourceId.equals(relation.getDatasourceId())
                || !normalizedTableName.equals(
                        SemanticUtils.normalizeObjectName(
                                relation.getSourceTableName(), "sourceTableName"))) {
            throw BusinessException.of(
                    ErrorCode.RESOURCE_NOT_FOUND, "Logical relation does not exist.");
        }
        if (!logicalTableRelationHelper.isVisible(scope, relation)) {
            throw BusinessException.of(ErrorCode.FORBIDDEN);
        }
        return relation;
    }
}
