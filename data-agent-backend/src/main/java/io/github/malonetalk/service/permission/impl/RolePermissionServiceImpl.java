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

import io.github.malonetalk.annotation.RequirePermission;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.mapper.ColumnSemanticInfoMapper;
import io.github.malonetalk.mapper.RoleCapabilityMapper;
import io.github.malonetalk.mapper.RoleHiddenColumnMapper;
import io.github.malonetalk.mapper.RoleTablePermissionMapper;
import io.github.malonetalk.mapper.SysRoleMapper;
import io.github.malonetalk.mapper.TableInfoMapper;
import io.github.malonetalk.model.bo.ColumnPermissionBo;
import io.github.malonetalk.model.bo.TablePermissionBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.converter.RoleConverter;
import io.github.malonetalk.model.dto.RoleDataScopeDto;
import io.github.malonetalk.model.dto.SaveColumnPermissionRequest;
import io.github.malonetalk.model.dto.SaveTablePermissionRequest;
import io.github.malonetalk.model.po.RoleHiddenColumn;
import io.github.malonetalk.service.permission.RolePermissionService;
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
    private final TableInfoMapper tableMetadata;
    private final ColumnSemanticInfoMapper columnMetadata;
    private final RoleCapabilityMapper mapper;
    private final RoleTablePermissionMapper roleTablePermissionMapper;
    private final RoleHiddenColumnMapper roleHiddenColumnMapper;
    private final SysRoleMapper roleMapper;
    private final RoleConverter converter;

    @Override
    public Set<String> getCapabilities(Integer roleId) {
        requireRole(roleId);
        return Set.copyOf(mapper.selectCodes(roleId));
    }

    @Transactional
    @Override
    @RequirePermission(value = PermissionEnum.SYS_ROLE_GRANT, userId = "#actor.userId()")
    public void saveCapabilities(UserContextBo actor, Integer roleId, Set<String> codes) {
        lockGrantRole(roleId);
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
        return converter.toTablePermissions(roleTablePermissionMapper.selectByRoleId(roleId));
    }

    @Transactional
    @Override
    @RequirePermission(value = PermissionEnum.SYS_ROLE_GRANT, userId = "#actor.userId()")
    public void saveDataScope(UserContextBo actor, Integer roleId, RoleDataScopeDto request) {
        lockGrantRole(roleId);
        validateTables(request.datasourceId(), request.tableNames());
        if (!new HashSet<>(request.tableNames()).equals(request.hiddenColumns().keySet())) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("Hidden columns must match granted tables.")
                    .toException();
        }
        validateHiddenColumns(request.datasourceId(), request.hiddenColumns());
        var hiddenColumns =
                converter.toHiddenColumns(roleId, request.datasourceId(), request.hiddenColumns());
        replaceDataScope(roleId, request.datasourceId(), request.tableNames(), hiddenColumns);
        log.info(
                "Data permission change: actor={}, role={}, request={}",
                actor.userId(),
                roleId,
                request);
    }

    @Transactional
    @Override
    @RequirePermission(value = PermissionEnum.SYS_ROLE_GRANT, userId = "#actor.userId()")
    public void savePermissions(
            UserContextBo actor, Integer roleId, SaveTablePermissionRequest request) {
        lockGrantRole(roleId);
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
    @RequirePermission(value = PermissionEnum.SYS_ROLE_GRANT, userId = "#actor.userId()")
    public void saveColumnPermissions(
            UserContextBo actor, Integer roleId, SaveColumnPermissionRequest request) {
        lockGrantRole(roleId);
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
        var requestedColumns = Map.of(request.tableName(), request.columnNames());
        validateHiddenColumns(request.datasourceId(), requestedColumns);
        var columns = converter.toHiddenColumns(roleId, request.datasourceId(), requestedColumns);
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
                tableMetadata.selectByDatasourceId(datasourceId).stream()
                        .map(t -> t.getTableName())
                        .collect(Collectors.toSet());
        if (!availableTables.containsAll(tableNames)
                || new HashSet<>(tableNames).size() != tableNames.size()) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("Unknown or duplicate tables.")
                    .toException();
        }
    }

    /** 检查隐藏列均存在且没有重复；通过后才可构造记录并替换已有授权。 */
    private void validateHiddenColumns(
            Integer datasourceId, Map<String, List<String>> requestedColumns) {
        Map<String, Set<String>> availableColumns =
                columnMetadata.selectByDatasourceId(datasourceId).stream()
                        .collect(
                                Collectors.groupingBy(
                                        c -> c.getTableName(),
                                        Collectors.mapping(
                                                c -> c.getColumnName(), Collectors.toSet())));
        requestedColumns.forEach(
                (table, columns) -> {
                    if (!availableColumns.getOrDefault(table, Set.of()).containsAll(columns)
                            || new HashSet<>(columns).size() != columns.size()) {
                        throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                                .message("Unknown or duplicate columns.")
                                .toException();
                    }
                });
    }

    @Override
    public List<ColumnPermissionBo> getColumnPermissions(Integer roleId, Integer datasourceId) {
        return converter.toColumnPermissions(
                roleHiddenColumnMapper.selectByRoleAndDatasource(roleId, datasourceId));
    }

    @Transactional
    @Override
    public void deleteByRoleId(Integer roleId) {
        mapper.deleteByRoleId(roleId);
        roleTablePermissionMapper.deleteByRoleId(roleId);
        roleHiddenColumnMapper.deleteByRoleId(roleId);
    }

    private void lockGrantRole(Integer roleId) {
        if (roleMapper.lockById(roleId) == null)
            throw BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND).toException();
    }

    private void requireRole(Integer roleId) {
        if (roleMapper.selectById(roleId) == null)
            throw BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND).toException();
    }
}
