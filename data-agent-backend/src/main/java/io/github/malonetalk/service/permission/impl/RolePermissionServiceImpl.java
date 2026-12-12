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
package io.github.malonetalk.service.permission.impl;

import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.mapper.RoleCapabilityMapper;
import io.github.malonetalk.mapper.RoleHiddenColumnMapper;
import io.github.malonetalk.mapper.RoleTablePermissionMapper;
import io.github.malonetalk.mapper.SysRoleMapper;
import io.github.malonetalk.model.bo.ColumnPermissionBo;
import io.github.malonetalk.model.bo.TablePermissionBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.dto.RoleDataScopeDto;
import io.github.malonetalk.model.dto.SaveColumnPermissionRequest;
import io.github.malonetalk.model.dto.SaveTablePermissionRequest;
import io.github.malonetalk.model.holder.UserContextHolder;
import io.github.malonetalk.model.po.RoleHiddenColumn;
import io.github.malonetalk.model.po.RoleTablePermission;
import io.github.malonetalk.service.permission.PermissionService;
import io.github.malonetalk.service.permission.RolePermissionService;
import io.github.malonetalk.service.semantic.SemanticMetadataQueryService;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class RolePermissionServiceImpl implements RolePermissionService {
    private final SemanticMetadataQueryService semanticMetadata;
    private final RoleCapabilityMapper mapper;
    private final RoleTablePermissionMapper roleTablePermissionMapper;
    private final RoleHiddenColumnMapper roleHiddenColumnMapper;
    private final SysRoleMapper roleMapper;
    private final PermissionService permissions;
    private final UserContextHolder holder;

    @Override
    public Set<String> getCapabilities(Integer roleId) {
        requireRole(roleId);
        return Set.copyOf(mapper.selectCodes(roleId));
    }

    @Transactional
    @Override
    public void saveCapabilities(Integer roleId, Set<String> codes) {
        var actor = requireGrantActor(roleId);
        codes.forEach(
                code -> {
                    var permission =
                            PermissionEnum.fromCode(code)
                                    .orElseThrow(
                                            () ->
                                                    BusinessErrorBuilder.forType(
                                                                    ErrorType.BAD_REQUEST)
                                                            .message("Unknown permission: " + code)
                                                            .toException());
                    if (permission.isSuperAdminOnly())
                        throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                                .message("Permission is super-admin only: " + code)
                                .toException();
                });
        Set<String> previous = Set.copyOf(mapper.selectCodes(roleId));
        mapper.deleteByRoleId(roleId);
        codes.forEach(code -> mapper.insert(roleId, code));
        log.info(
                "Permission grant: actor={}, role={}, before={}, after={}",
                actor.userId(),
                roleId,
                previous,
                codes);
    }

    @Override
    public List<TablePermissionBo> getPermissions(Integer roleId) {
        List<RoleTablePermission> perms = roleTablePermissionMapper.selectByRoleId(roleId);
        return perms.stream()
                .collect(
                        Collectors.groupingBy(
                                RoleTablePermission::getDatasourceId,
                                Collectors.mapping(
                                        RoleTablePermission::getTableName, Collectors.toList())))
                .entrySet()
                .stream()
                .map(e -> new TablePermissionBo(e.getKey(), e.getValue()))
                .toList();
    }

    @Transactional
    @Override
    public void saveDataScope(Integer roleId, RoleDataScopeDto request) {
        var actor = requireGrantActor(roleId);
        validateTables(request.datasourceId(), request.tableNames());
        if (!new HashSet<>(request.tableNames()).equals(request.hiddenColumns().keySet())) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("Hidden columns must match granted tables.")
                    .toException();
        }
        var hiddenColumns = hiddenColumns(roleId, request.datasourceId(), request.hiddenColumns());
        replaceDataScope(roleId, request.datasourceId(), request.tableNames(), hiddenColumns);
        log.info(
                "Data permission change: actor={}, role={}, request={}",
                actor.userId(),
                roleId,
                request);
    }

    @Transactional
    @Override
    public void savePermissions(Integer roleId, SaveTablePermissionRequest request) {
        var actor = requireGrantActor(roleId);
        validateTables(request.datasourceId(), request.tableNames());
        var granted = new HashSet<>(request.tableNames());
        var retainedColumns =
                roleHiddenColumnMapper
                        .selectByRoleAndDatasource(roleId, request.datasourceId())
                        .stream()
                        .filter(column -> granted.contains(column.getTableName()))
                        .toList();
        replaceDataScope(roleId, request.datasourceId(), request.tableNames(), retainedColumns);
        log.info(
                "Table permission change: actor={}, role={}, request={}",
                actor.userId(),
                roleId,
                request);
    }

    @Transactional
    @Override
    public void saveColumnPermissions(Integer roleId, SaveColumnPermissionRequest request) {
        var actor = requireGrantActor(roleId);
        boolean granted =
                roleTablePermissionMapper
                        .selectByRoleAndDatasource(roleId, request.datasourceId())
                        .stream()
                        .anyMatch(table -> table.getTableName().equals(request.tableName()));
        if (!granted) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("Table is not granted.")
                    .toException();
        }
        var columns =
                hiddenColumns(
                        roleId,
                        request.datasourceId(),
                        Map.of(request.tableName(), request.columnNames()));
        roleHiddenColumnMapper.deleteByRoleDatasourceAndTable(
                roleId, request.datasourceId(), request.tableName());
        if (!columns.isEmpty()) roleHiddenColumnMapper.insertColumns(columns);
        log.info(
                "Column permission change: actor={}, role={}, request={}",
                actor.userId(),
                roleId,
                request);
    }

    private void replaceDataScope(
            Integer roleId,
            Integer datasourceId,
            List<String> tableNames,
            List<RoleHiddenColumn> hiddenColumns) {
        roleTablePermissionMapper.deleteByRoleAndDatasource(roleId, datasourceId);
        roleHiddenColumnMapper.deleteByRoleAndDatasource(roleId, datasourceId);
        if (!tableNames.isEmpty())
            roleTablePermissionMapper.insertTables(roleId, datasourceId, tableNames);
        if (!hiddenColumns.isEmpty()) roleHiddenColumnMapper.insertColumns(hiddenColumns);
    }

    private void validateTables(Integer datasourceId, List<String> tableNames) {
        var availableTables =
                semanticMetadata.tables(datasourceId).stream()
                        .map(t -> t.getTableName())
                        .collect(Collectors.toSet());
        if (!availableTables.containsAll(tableNames)
                || new HashSet<>(tableNames).size() != tableNames.size()) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("Unknown or duplicate tables.")
                    .toException();
        }
    }

    private List<RoleHiddenColumn> hiddenColumns(
            Integer roleId, Integer datasourceId, Map<String, List<String>> requestedColumns) {
        Map<String, Set<String>> availableColumns =
                semanticMetadata.columns(datasourceId).stream()
                        .collect(
                                Collectors.groupingBy(
                                        c -> c.getTableName(),
                                        Collectors.mapping(
                                                c -> c.getColumnName(), Collectors.toSet())));
        List<RoleHiddenColumn> hiddenColumns = new ArrayList<>();
        requestedColumns.forEach(
                (table, columns) -> {
                    if (!availableColumns.getOrDefault(table, Set.of()).containsAll(columns)
                            || new HashSet<>(columns).size() != columns.size()) {
                        throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                                .message("Unknown or duplicate columns.")
                                .toException();
                    }
                    columns.forEach(
                            column -> {
                                RoleHiddenColumn hidden = new RoleHiddenColumn();
                                hidden.setRoleId(roleId);
                                hidden.setDatasourceId(datasourceId);
                                hidden.setTableName(table);
                                hidden.setColumnName(column);
                                hiddenColumns.add(hidden);
                            });
                });
        return hiddenColumns;
    }

    @Override
    public List<ColumnPermissionBo> getColumnPermissions(Integer roleId, Integer datasourceId) {
        List<RoleHiddenColumn> perms =
                roleHiddenColumnMapper.selectByRoleAndDatasource(roleId, datasourceId);
        return perms.stream()
                .collect(
                        Collectors.groupingBy(
                                RoleHiddenColumn::getTableName,
                                Collectors.mapping(
                                        RoleHiddenColumn::getColumnName, Collectors.toList())))
                .entrySet()
                .stream()
                .map(e -> new ColumnPermissionBo(e.getKey(), e.getValue()))
                .toList();
    }

    @Transactional
    @Override
    public void deleteByRoleId(Integer roleId) {
        mapper.deleteByRoleId(roleId);
        roleTablePermissionMapper.deleteByRoleId(roleId);
        roleHiddenColumnMapper.deleteByRoleId(roleId);
    }

    private UserContextBo requireGrantActor(Integer roleId) {
        var actor = holder.checkAndGet();
        permissions.requireSuperAdmin(actor);
        if (roleMapper.lockById(roleId) == null)
            throw BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND).toException();
        return actor;
    }

    private void requireRole(Integer roleId) {
        if (roleMapper.selectById(roleId) == null)
            throw BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND).toException();
    }
}
