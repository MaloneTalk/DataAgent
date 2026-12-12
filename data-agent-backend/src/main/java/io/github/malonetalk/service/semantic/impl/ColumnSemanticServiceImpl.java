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
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.helper.semantic.SemanticAvailabilityHelper;
import io.github.malonetalk.mapper.ColumnSemanticInfoMapper;
import io.github.malonetalk.mapper.TableInfoMapper;
import io.github.malonetalk.model.bo.ColumnPromptResponse;
import io.github.malonetalk.model.bo.ColumnSemanticResponse;
import io.github.malonetalk.model.bo.PageResponse;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.converter.SemanticConverter;
import io.github.malonetalk.model.dto.ColumnSemanticPageQuery;
import io.github.malonetalk.model.dto.ColumnSemanticUpdateRequest;
import io.github.malonetalk.model.po.ColumnInfo;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.model.po.TableInfo;
import io.github.malonetalk.service.datasource.DatasourceQueryService;
import io.github.malonetalk.service.permission.DataPermissionService;
import io.github.malonetalk.service.semantic.ColumnSemanticService;
import io.github.malonetalk.service.semantic.SemanticMergeService;
import io.github.malonetalk.utils.SemanticUtils;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ColumnSemanticServiceImpl implements ColumnSemanticService {

    private final DatasourceQueryService datasourceService;
    private final DataPermissionService dataPermissions;
    private final TableInfoMapper tableInfoMapper;
    private final ColumnSemanticInfoMapper columnSemanticInfoMapper;
    private final SemanticMergeService semanticMergeService;
    private final SemanticConverter semanticConverter;

    @Override
    public PageResponse<ColumnSemanticResponse> getColumnPage(
            ColumnSemanticPageQuery query, UserContextBo user) {
        SemanticUtils.requireDatasourceId(query.datasourceId());
        String normalizedTableName =
                SemanticUtils.requireTrimmed(
                        query.tableName(), "Missing tableName for column semantic page query.");
        int pageNumber = PageResponse.resolvePage(query.page());
        int pageSize = PageResponse.resolvePageSize(query.pageSize());
        if (datasourceService.findById(query.datasourceId()).isEmpty()) {
            return PageResponse.empty(pageNumber, pageSize);
        }
        boolean sortDescending = SemanticUtils.isDescendingSort(query.sortOrder());
        IPage<ColumnInfo> page =
                columnSemanticInfoMapper.selectPageByDatasourceIdAndTableName(
                        new Page<>(pageNumber, pageSize),
                        new ColumnSemanticPageQuery(
                                query.datasourceId(),
                                normalizedTableName,
                                pageNumber,
                                pageSize,
                                SemanticUtils.trimToNull(query.keyword()),
                                query.sortOrder()),
                        sortDescending,
                        dataPermissions.roleScope(user).orElse(null));
        List<ColumnSemanticResponse> responses =
                page.getRecords().stream()
                        .map(
                                column ->
                                        semanticConverter.toResponse(
                                                column, SemanticAvailabilityHelper.status(column)))
                        .toList();
        return PageResponse.of(responses, page.getTotal(), pageNumber, pageSize);
    }

    @Override
    public void updateColumnSemantic(
            String tableName, ColumnSemanticUpdateRequest request, UserContextBo user) {
        requireDatasource(request.datasourceId());
        String normalizedTableName =
                SemanticUtils.normalizeObjectName(
                        tableName, "Missing tableName for column semantic update.");
        String columnName =
                SemanticUtils.requireTrimmed(
                        request.columnName(), "Missing columnName for column semantic update.");
        String normalizedColumnName = columnName.toLowerCase(Locale.ROOT);
        requireColumnAccess(
                request.datasourceId(), normalizedTableName, List.of(normalizedColumnName), user);
        ColumnInfo existing =
                columnSemanticInfoMapper.selectByDatasourceIdAndTableNameAndColumnName(
                        request.datasourceId(), normalizedTableName, normalizedColumnName);
        if (existing == null) {
            TableInfo tableInfo =
                    tableInfoMapper.selectByDatasourceIdAndTableName(
                            request.datasourceId(), normalizedTableName);
            if (tableInfo == null) {
                throw BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                        .message("Table semantic metadata does not exist: " + normalizedTableName)
                        .toException();
            }
            ColumnInfo columnInfo = new ColumnInfo();
            columnInfo.setDatasourceId(request.datasourceId());
            columnInfo.setTableId(tableInfo.getId());
            columnInfo.setColumnName(columnName);
            columnInfo.setPrimaryKey(Boolean.FALSE);
            semanticConverter.updateColumnSemantic(request, columnInfo);
            columnInfo.setPhysicalStatus(Boolean.FALSE);
            columnInfo.setCreateTime(LocalDateTime.now());
            columnInfo.setUpdateTime(LocalDateTime.now());
            columnSemanticInfoMapper.insert(columnInfo);
            return;
        }
        semanticConverter.updateColumnSemantic(request, existing);
        existing.setUpdateTime(LocalDateTime.now());
        columnSemanticInfoMapper.updateSemanticFields(existing);
    }

    @Override
    public List<ColumnPromptResponse> getMergedTableSchema(Integer datasourceId, String tableName) {
        return semanticMergeService.getTableSchema(requireDatasource(datasourceId), tableName);
    }

    @Transactional
    @Override
    public void resetColumnSemantic(
            Integer datasourceId, String tableName, String columnName, UserContextBo user) {
        requireDatasource(datasourceId);
        requireColumnAccess(datasourceId, tableName, List.of(columnName), user);
        ColumnInfo existing =
                columnSemanticInfoMapper.selectByDatasourceIdAndTableNameAndColumnName(
                        datasourceId, tableName, columnName);
        if (existing == null) {
            throw BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                    .message("Column semantic metadata does not exist.")
                    .toException();
        }
        resetColumnRecords(datasourceId, List.of(existing));
    }

    @Transactional
    @Override
    public int resetColumnSemantics(
            Integer datasourceId, String tableName, List<String> columnNames, UserContextBo user) {
        requireDatasource(datasourceId);
        String normalizedTableName =
                SemanticUtils.requireTrimmed(
                        tableName, "Missing tableName for batch column semantic reset.");
        if (columnNames == null || columnNames.isEmpty()) {
            return 0;
        }
        Set<String> normalizedColumnNames =
                columnNames.stream()
                        .map(
                                columnName ->
                                        SemanticUtils.normalizeObjectName(
                                                columnName,
                                                "Missing columnName for batch column semantic"
                                                        + " reset."))
                        .collect(Collectors.toCollection(LinkedHashSet::new));
        requireColumnAccess(datasourceId, normalizedTableName, normalizedColumnNames, user);
        List<ColumnInfo> matchedColumns =
                columnSemanticInfoMapper
                        .selectByDatasourceIdAndTableName(datasourceId, normalizedTableName)
                        .stream()
                        .filter(
                                column ->
                                        normalizedColumnNames.contains(
                                                SemanticUtils.normalizeObjectName(
                                                        column.getColumnName(),
                                                        "Missing columnName while matching column"
                                                                + " semantic reset.")))
                        .toList();
        if (matchedColumns.isEmpty()) {
            return 0;
        }
        if (matchedColumns.size() != normalizedColumnNames.size()) {
            throw BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                    .message(
                            "Some column semantic metadata does not exist for table "
                                    + normalizedTableName
                                    + ".")
                    .toException();
        }
        return resetColumnRecords(datasourceId, matchedColumns);
    }

    private int resetColumnRecords(Integer datasourceId, List<ColumnInfo> columns) {
        List<Integer> resetIds = new ArrayList<>();
        List<Integer> deleteIds = new ArrayList<>();
        // 仅删除明确标记为物理缺失的列；其他记录保留并重置语义字段。
        for (ColumnInfo column : columns) {
            (Boolean.FALSE.equals(column.getPhysicalStatus()) ? deleteIds : resetIds)
                    .add(column.getId());
        }
        int affected = 0;
        if (!deleteIds.isEmpty()) {
            affected +=
                    columnSemanticInfoMapper.deletePhysicalMissingByIds(datasourceId, deleteIds);
        }
        if (!resetIds.isEmpty()) {
            affected += restoreColumnDefaults(datasourceId, resetIds);
        }
        return affected;
    }

    /** 恢复物理描述和默认可见性；表归属子查询保留原 JOIN 更新的范围约束。 */
    private int restoreColumnDefaults(Integer datasourceId, List<Integer> ids) {
        return columnSemanticInfoMapper.update(
                Wrappers.<ColumnInfo>update()
                        .apply(
                                "table_id IN (SELECT id FROM table_info WHERE datasource_id = {0})",
                                datasourceId)
                        .in("id", ids)
                        .and(q -> q.isNull("physical_status").or().ne("physical_status", 0))
                        .setSql("column_description = physical_column_description")
                        .set("semantic_type", null)
                        .set("is_visible", true));
    }

    private DatasourcePo requireDatasource(Integer datasourceId) {
        SemanticUtils.requireDatasourceId(datasourceId);
        return datasourceService
                .findById(datasourceId)
                .orElseThrow(
                        () ->
                                BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                                        .message("Datasource does not exist: " + datasourceId)
                                        .toException());
    }

    private void requireColumnAccess(
            Integer datasourceId, String table, Collection<String> columns, UserContextBo user) {
        var scope = dataPermissions.loadScope(user, datasourceId);
        if (!scope.canColumns(table, columns)) {
            throw BusinessErrorBuilder.forType(ErrorType.FORBIDDEN).toException();
        }
    }
}
