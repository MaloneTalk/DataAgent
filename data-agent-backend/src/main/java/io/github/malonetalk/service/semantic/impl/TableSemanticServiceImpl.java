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

import static io.github.malonetalk.common.SemanticConstants.DEFAULT_DOMAIN;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.helper.semantic.SemanticAvailabilityHelper;
import io.github.malonetalk.mapper.ColumnSemanticInfoMapper;
import io.github.malonetalk.mapper.TableInfoMapper;
import io.github.malonetalk.model.bo.DataPermissionScopeBo;
import io.github.malonetalk.model.bo.TablePromptResponse;
import io.github.malonetalk.model.bo.TableSemanticResponse;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.converter.SemanticConverter;
import io.github.malonetalk.model.dto.TableSemanticPageQuery;
import io.github.malonetalk.model.dto.TableSemanticUpdateRequest;
import io.github.malonetalk.model.po.ColumnInfo;
import io.github.malonetalk.model.po.TableInfo;
import io.github.malonetalk.service.datasource.DatasourceQueryService;
import io.github.malonetalk.service.datasource.DatasourceWriteLockService;
import io.github.malonetalk.service.permission.DataPermissionService;
import io.github.malonetalk.service.semantic.SemanticMergeService;
import io.github.malonetalk.service.semantic.TableSemanticService;
import io.github.malonetalk.utils.PageQueryUtils;
import io.github.malonetalk.utils.SemanticUtils;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TableSemanticServiceImpl implements TableSemanticService {

    private final DatasourceQueryService datasourceService;
    private final DataPermissionService dataPermissions;
    private final TableInfoMapper tableInfoMapper;
    private final ColumnSemanticInfoMapper columnSemanticInfoMapper;
    private final DatasourceWriteLockService datasourceLocks;
    private final SemanticMergeService semanticMergeService;
    private final SemanticConverter semanticConverter;

    @Transactional(readOnly = true)
    @Override
    public IPage<TableSemanticResponse> getTablePage(
            TableSemanticPageQuery query, UserContextBo user) {
        SemanticUtils.requireDatasourceId(query.datasourceId());
        int pageNumber = PageQueryUtils.resolvePage(query.page());
        int pageSize = PageQueryUtils.resolvePageSize(query.pageSize());
        if (datasourceService.findById(query.datasourceId()).isEmpty()) {
            return new Page<>(pageNumber, pageSize);
        }
        boolean sortDescending = SemanticUtils.isDescendingSort(query.sortOrder());
        IPage<TableInfo> page =
                tableInfoMapper.selectPageByDatasourceId(
                        new Page<>(pageNumber, pageSize),
                        new TableSemanticPageQuery(
                                query.datasourceId(),
                                pageNumber,
                                pageSize,
                                SemanticUtils.trimToNull(query.keyword()),
                                query.sortOrder()),
                        sortDescending,
                        dataPermissions.roleScope(user).orElse(null));
        if (page.getRecords().isEmpty()) {
            return new Page<>(pageNumber, pageSize, page.getTotal());
        }
        var scope = dataPermissions.loadGrantedScope(user, query.datasourceId());
        Map<Integer, Set<String>> physicalColumns =
                physicalBusinessKeyColumns(query.datasourceId(), page.getRecords(), scope);
        List<TableSemanticResponse> responses =
                page.getRecords().stream()
                        .map(
                                table ->
                                        semanticConverter.toResponse(
                                                table,
                                                SemanticAvailabilityHelper.status(table),
                                                SemanticAvailabilityHelper.businessKeyInvalidReason(
                                                        table,
                                                        physicalColumns.getOrDefault(
                                                                table.getId(), Set.of())),
                                                scope.canColumns(
                                                        table.getTableName(),
                                                        table.getBusinessKeyColumns())))
                        .toList();
        return new Page<TableSemanticResponse>(pageNumber, pageSize, page.getTotal())
                .setRecords(responses);
    }

    /** 仅为可见且有物理表的业务键加载列，避免分页装配引入无权读取的字段。 */
    private Map<Integer, Set<String>> physicalBusinessKeyColumns(
            Integer datasourceId, List<TableInfo> tables, DataPermissionScopeBo scope) {
        Set<Integer> tableIds =
                tables.stream()
                        .filter(table -> !table.getBusinessKeyColumns().isEmpty())
                        .filter(SemanticAvailabilityHelper::hasPhysicalTable)
                        .filter(
                                table ->
                                        scope.canColumns(
                                                table.getTableName(),
                                                table.getBusinessKeyColumns()))
                        .map(TableInfo::getId)
                        .collect(Collectors.toSet());
        List<ColumnInfo> columns =
                tableIds.isEmpty()
                        ? List.of()
                        : columnSemanticInfoMapper.selectByDatasourceIdAndTableIds(
                                datasourceId, tableIds);
        return columns.stream()
                .filter(SemanticAvailabilityHelper::hasPhysicalColumn)
                .collect(
                        Collectors.groupingBy(
                                ColumnInfo::getTableId,
                                Collectors.mapping(
                                        column ->
                                                SemanticUtils.normalizeObjectName(
                                                        column.getColumnName(),
                                                        "Missing columnName."),
                                        Collectors.toSet())));
    }

    @Override
    public List<String> listTableNames(Integer datasourceId, UserContextBo user) {
        SemanticUtils.requireDatasourceId(datasourceId);
        if (datasourceService.findById(datasourceId).isEmpty()) {
            return List.of();
        }
        var scope = dataPermissions.loadScope(user, datasourceId);
        return tableInfoMapper.selectByDatasourceId(datasourceId).stream()
                .filter(table -> scope.canTable(table.getTableName()))
                .map(TableInfo::getTableName)
                .filter(tableName -> tableName != null && !tableName.isBlank())
                .map(String::trim)
                .distinct()
                .sorted(String::compareToIgnoreCase)
                .toList();
    }

    @Override
    public List<String> listAvailableDomains(Integer datasourceId, UserContextBo user) {
        SemanticUtils.requireDatasourceId(datasourceId);
        if (datasourceService.findById(datasourceId).isEmpty()) {
            return List.of();
        }
        var scope = dataPermissions.loadScope(user, datasourceId);
        return tableInfoMapper.selectByDatasourceId(datasourceId).stream()
                .filter(table -> scope.canTable(table.getTableName()))
                .map(TableInfo::getDomain)
                .filter(domain -> domain != null && !domain.isBlank())
                .map(String::trim)
                .distinct()
                .sorted(String::compareToIgnoreCase)
                .toList();
    }

    @Override
    public List<TablePromptResponse> listMergedTablesByDomains(
            Integer datasourceId, List<String> domains) {
        SemanticUtils.requireDatasourceId(datasourceId);
        return datasourceService
                .findById(datasourceId)
                .map(
                        datasource ->
                                semanticMergeService.listVisibleTablesByDomains(
                                        datasource, domains))
                .orElseGet(List::of);
    }

    @Transactional
    @Override
    public void updateTableSemantic(TableSemanticUpdateRequest request, UserContextBo user) {
        SemanticUtils.requireDatasourceId(request.datasourceId());
        datasourceLocks.lock(request.datasourceId());
        String tableName =
                SemanticUtils.requireTrimmed(
                        request.tableName(), "Missing tableName for table semantic update.");
        String normalizedTableName = tableName.toLowerCase(Locale.ROOT);
        var scope = dataPermissions.loadScope(user, request.datasourceId());
        scope.requireTable(normalizedTableName);
        TableInfo existing =
                tableInfoMapper.selectByDatasourceIdAndTableName(
                        request.datasourceId(), normalizedTableName);
        if (existing == null) {
            TableInfo tableInfo = new TableInfo();
            tableInfo.setDatasourceId(request.datasourceId());
            tableInfo.setTableName(tableName);
            semanticConverter.updateTableSemantic(request, tableInfo);
            tableInfo.setPhysicalStatus(Boolean.FALSE);
            Optional.ofNullable(request.businessKeyColumns())
                    .ifPresent(columns -> updateBusinessKey(tableInfo, columns, scope));
            tableInfo.setCreateTime(LocalDateTime.now());
            tableInfo.setUpdateTime(LocalDateTime.now());
            tableInfoMapper.insert(tableInfo);
            return;
        }
        Optional.ofNullable(request.businessKeyColumns())
                .ifPresent(columns -> updateBusinessKey(existing, columns, scope));
        semanticConverter.updateTableSemantic(request, existing);
        existing.setUpdateTime(LocalDateTime.now());
        tableInfoMapper.updateSemanticFields(existing);
    }

    private void updateBusinessKey(
            TableInfo table, List<String> requestedColumns, DataPermissionScopeBo scope) {
        if (!scope.canColumns(table.getTableName(), table.getBusinessKeyColumns())) {
            throw BusinessErrorBuilder.forType(ErrorType.FORBIDDEN)
                    .message("无权修改包含未授权字段的业务唯一键")
                    .toException();
        }
        List<String> normalized =
                requestedColumns.stream()
                        .map(name -> SemanticUtils.normalizeObjectName(name, "业务唯一键字段不能为空"))
                        .toList();
        if (new LinkedHashSet<>(normalized).size() != normalized.size()) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("业务唯一键字段不能重复")
                    .toException();
        }
        if (!scope.canColumns(table.getTableName(), normalized)) {
            throw BusinessErrorBuilder.forType(ErrorType.FORBIDDEN)
                    .message("业务唯一键包含未授权字段")
                    .toException();
        }
        // 未修改时保留已失效的配置，允许独立修改描述、粒度等语义信息。
        if (normalized.equals(
                table.getBusinessKeyColumns().stream()
                        .map(name -> SemanticUtils.normalizeObjectName(name, "业务唯一键字段不能为空"))
                        .toList())) {
            return;
        }
        if (normalized.isEmpty()) {
            table.setBusinessKeyColumns(List.of());
            return;
        }
        if (!SemanticAvailabilityHelper.hasPhysicalTable(table)) {
            throw BusinessErrorBuilder.forType(ErrorType.TABLE_NOT_SYNCHRONIZED)
                    .message("请先同步数据库对象后再配置业务唯一键")
                    .toException();
        }
        Map<String, String> physicalColumns =
                columnSemanticInfoMapper
                        .selectByDatasourceIdAndTableName(
                                table.getDatasourceId(), table.getTableName())
                        .stream()
                        .filter(SemanticAvailabilityHelper::hasPhysicalColumn)
                        .collect(
                                Collectors.toMap(
                                        column ->
                                                SemanticUtils.normalizeObjectName(
                                                        column.getColumnName(),
                                                        "Missing columnName."),
                                        ColumnInfo::getColumnName));
        if (!physicalColumns.keySet().containsAll(normalized)) {
            throw BusinessErrorBuilder.forType(ErrorType.COLUMN_NOT_SYNCHRONIZED)
                    .message("业务唯一键只能使用当前已同步且存在的字段")
                    .toException();
        }
        table.setBusinessKeyColumns(normalized.stream().map(physicalColumns::get).toList());
    }

    @Transactional
    @Override
    public void resetTableSemantic(Integer datasourceId, String tableName, UserContextBo user) {
        SemanticUtils.requireDatasourceId(datasourceId);
        datasourceLocks.lock(datasourceId);
        String normalizedTableName =
                SemanticUtils.requireTrimmed(
                        tableName, "Missing tableName for table semantic reset.");
        var scope = dataPermissions.loadScope(user, datasourceId);
        scope.requireTable(normalizedTableName);
        TableInfo existing =
                tableInfoMapper.selectByDatasourceIdAndTableName(datasourceId, normalizedTableName);
        if (existing == null) {
            throw BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                    .message("Table semantic metadata does not exist.")
                    .toException();
        }
        resetTableRecords(datasourceId, List.of(existing), scope);
    }

    @Transactional
    @Override
    public int resetTableSemantics(
            Integer datasourceId, List<String> tableNames, UserContextBo user) {
        SemanticUtils.requireDatasourceId(datasourceId);
        datasourceLocks.lock(datasourceId);
        if (tableNames == null || tableNames.isEmpty()) {
            return 0;
        }
        Set<String> normalizedNames =
                tableNames.stream()
                        .map(
                                name ->
                                        SemanticUtils.normalizeObjectName(
                                                name,
                                                "Missing tableName for batch table semantic"
                                                        + " reset."))
                        .collect(Collectors.toCollection(LinkedHashSet::new));
        var scope = dataPermissions.loadScope(user, datasourceId);
        normalizedNames.forEach(scope::requireTable);
        List<TableInfo> matchedTables =
                tableInfoMapper.selectByDatasourceIdAndTableNames(
                        datasourceId, List.copyOf(normalizedNames));
        if (matchedTables.isEmpty()) {
            return 0;
        }
        if (matchedTables.size() != normalizedNames.size()) {
            throw BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                    .message(
                            "Some table semantic metadata does not exist for datasource "
                                    + datasourceId
                                    + ".")
                    .toException();
        }
        return resetTableRecords(datasourceId, matchedTables, scope);
    }

    private int resetTableRecords(
            Integer datasourceId, List<TableInfo> tables, DataPermissionScopeBo scope) {
        List<Integer> resetIds = new ArrayList<>();
        List<Integer> deleteIds = new ArrayList<>();
        // 仅删除明确标记为物理缺失的表；其他记录保留并重置语义字段。
        for (TableInfo table : tables) {
            if (!scope.canColumns(table.getTableName(), table.getBusinessKeyColumns())) {
                throw BusinessErrorBuilder.forType(ErrorType.FORBIDDEN)
                        .message("无权重置包含未授权字段的业务唯一键")
                        .toException();
            }
            (Boolean.FALSE.equals(table.getPhysicalStatus()) ? deleteIds : resetIds)
                    .add(table.getId());
        }
        int affected = 0;
        if (!deleteIds.isEmpty()) {
            affected += tableInfoMapper.deletePhysicalMissingByIds(datasourceId, deleteIds);
        }
        if (!resetIds.isEmpty()) {
            affected += restoreTableDefaults(datasourceId, resetIds);
        }
        return affected;
    }

    /** 重置业务覆盖值并恢复可见性；更新时仍校验归属与物理状态，防止覆盖并发变更。 */
    private int restoreTableDefaults(Integer datasourceId, List<Integer> ids) {
        return tableInfoMapper.update(
                Wrappers.<TableInfo>update()
                        .eq("datasource_id", datasourceId)
                        .in("id", ids)
                        .and(q -> q.isNull("physical_status").or().ne("physical_status", 0))
                        .setSql("table_description = physical_table_description")
                        .set("data_granularity", null)
                        .set("business_key_columns_json", null)
                        .set("domain", DEFAULT_DOMAIN)
                        .set("is_visible", true));
    }
}
