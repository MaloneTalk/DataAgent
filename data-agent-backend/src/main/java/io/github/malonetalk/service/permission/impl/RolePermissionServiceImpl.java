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

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.malonetalk.annotation.OperationLog;
import io.github.malonetalk.annotation.RequirePermission;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.helper.permission.RowPolicyHelper;
import io.github.malonetalk.mapper.ColumnSemanticInfoMapper;
import io.github.malonetalk.mapper.RoleCapabilityLogMapper;
import io.github.malonetalk.mapper.RoleCapabilityMapper;
import io.github.malonetalk.mapper.RoleHiddenColumnMapper;
import io.github.malonetalk.mapper.RoleRowPermissionMapper;
import io.github.malonetalk.mapper.RoleTablePermissionMapper;
import io.github.malonetalk.mapper.SysRoleMapper;
import io.github.malonetalk.mapper.TableInfoMapper;
import io.github.malonetalk.model.bo.ColumnPermissionBo;
import io.github.malonetalk.model.bo.RoleCapabilityLogBo;
import io.github.malonetalk.model.bo.RoleDataScopeBo;
import io.github.malonetalk.model.bo.RowPolicyBo;
import io.github.malonetalk.model.bo.TablePermissionBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.converter.RoleConverter;
import io.github.malonetalk.model.converter.RowPermissionConverter;
import io.github.malonetalk.model.dto.BaseBatchQueryDto;
import io.github.malonetalk.model.dto.RoleDataScopeDto;
import io.github.malonetalk.model.dto.SaveColumnPermissionRequest;
import io.github.malonetalk.model.dto.SaveTablePermissionRequest;
import io.github.malonetalk.model.po.ColumnInfo;
import io.github.malonetalk.model.po.RoleCapabilityLogPo;
import io.github.malonetalk.model.po.RoleHiddenColumnPo;
import io.github.malonetalk.model.po.RoleRowPermissionPo;
import io.github.malonetalk.model.po.RoleTablePermissionPo;
import io.github.malonetalk.service.permission.RolePermissionService;
import io.github.malonetalk.utils.PageQueryUtils;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RolePermissionServiceImpl implements RolePermissionService {
    private final TableInfoMapper tableMetadata;
    private final ColumnSemanticInfoMapper columnMetadata;
    private final RoleCapabilityMapper mapper;
    private final RoleTablePermissionMapper roleTablePermissionMapper;
    private final RoleHiddenColumnMapper roleHiddenColumnMapper;
    private final SysRoleMapper roleMapper;
    private final RoleConverter converter;
    private final RoleCapabilityLogMapper capabilityLogs;
    private final RoleRowPermissionMapper rowPermissions;
    private final RowPermissionConverter rowConverter;

    @Override
    public IPage<RoleCapabilityLogBo> getCapabilityLogs(Integer roleId, BaseBatchQueryDto query) {
        requireRole(roleId);
        int current = PageQueryUtils.resolvePage(query.getPage());
        int size = PageQueryUtils.resolvePageSize(query.getPageSize());
        return capabilityLogs
                .selectPage(
                        new Page<>(current, size),
                        Wrappers.<RoleCapabilityLogPo>lambdaQuery()
                                .eq(RoleCapabilityLogPo::getRoleId, roleId)
                                .orderByDesc(
                                        RoleCapabilityLogPo::getCreateTime,
                                        RoleCapabilityLogPo::getId))
                .convert(converter::toLogBo);
    }

    @Override
    public Set<String> getCapabilities(Integer roleId) {
        requireRole(roleId);
        return Set.copyOf(mapper.selectCodes(roleId));
    }

    /** 锁定角色并校验权限编码后，在同一事务内替换该角色的功能授权。 */
    @Transactional
    @Override
    @RequirePermission(value = PermissionEnum.SYS_ROLE_GRANT, userId = "#actor.userId()")
    @OperationLog(
            value = "role.capabilities.update",
            userId = "#actor.userId()",
            resourceId = "#roleId")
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
                        throw BusinessErrorBuilder.forType(ErrorType.FORBIDDEN)
                                .message("Permission is super-admin only: " + code)
                                .toException();
                });
        Set<String> previous = Set.copyOf(mapper.selectCodes(roleId));
        if (previous.equals(codes)) return;

        RoleCapabilityLogPo log = new RoleCapabilityLogPo();
        log.setRoleId(roleId);
        log.setOperatorName(actor.displayName());
        log.setBeforeCodes(previous.stream().sorted().toList());
        log.setAfterCodes(codes.stream().sorted().toList());
        mapper.deleteByRoleId(roleId);
        if (!log.getAfterCodes().isEmpty()) {
            mapper.insert(converter.toCapabilityRows(roleId, log.getAfterCodes()));
        }
        capabilityLogs.insert(log);
    }

    @Override
    public List<TablePermissionBo> getPermissions(Integer roleId) {
        return converter.toTablePermissions(roleTablePermissionMapper.selectByRoleId(roleId));
    }

    @Override
    @RequirePermission(value = PermissionEnum.SYS_ROLE_GRANT, userId = "#actor.userId()")
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public RoleDataScopeBo getDataScope(UserContextBo actor, Integer roleId, Integer datasourceId) {
        requireRole(roleId);
        return currentScope(roleId, datasourceId);
    }

    private RoleDataScopeBo currentScope(Integer roleId, Integer datasourceId) {
        return rowConverter.scope(
                roleId,
                datasourceId,
                roleTablePermissionMapper.selectByRoleAndDatasource(roleId, datasourceId),
                roleHiddenColumnMapper.selectByRoleAndDatasource(roleId, datasourceId),
                rowPermissions.selectByRoleAndDatasource(roleId, datasourceId));
    }

    /** 锁定角色后检查当前版本，避免旧弹窗覆盖已收紧的限制。表、列、行在同一事务内替换。 */
    @Transactional
    @Override
    @RequirePermission(value = PermissionEnum.SYS_ROLE_GRANT, userId = "#actor.userId()")
    @OperationLog(
            value = "role.data_scope.update",
            userId = "#actor.userId()",
            resourceId = "#request.datasourceId()",
            roleId = "#roleId")
    public void saveDataScope(UserContextBo actor, Integer roleId, RoleDataScopeDto request) {
        lockGrantRole(roleId);
        var datasourceId = request.datasourceId();
        if (!currentScope(roleId, datasourceId).scopeVersion().equals(request.scopeVersion()))
            throw BusinessErrorBuilder.forType(ErrorType.ROLE_DATA_SCOPE_CHANGED).toException();
        validateTables(datasourceId, request.tableNames());
        var tables = new HashSet<>(request.tableNames());
        if (!tables.equals(request.hiddenColumns().keySet())
                || !tables.equals(request.rowPolicies().keySet()))
            throw BusinessErrorBuilder.forType(ErrorType.ROLE_DATA_SCOPE_INCOMPLETE).toException();

        var columns = validateHiddenColumns(datasourceId, request.hiddenColumns());
        var rows = new ArrayList<RoleRowPermissionPo>();
        request.rowPolicies()
                .forEach(
                        (table, raw) -> {
                            var policy = RowPermissionConverter.fromRequest(raw);
                            for (var condition : policy.conditions()) {
                                var type =
                                        RowPolicyHelper.requireType(
                                                condition, columns.getOrDefault(table, List.of()));
                                if (condition.source() == RowPolicyBo.Source.FIXED)
                                    RowPermissionConverter.fixedValues(condition, type);
                            }
                            rows.addAll(
                                    RowPermissionConverter.toRows(
                                            roleId, datasourceId, table, policy));
                        });
        replaceDataScope(
                roleId,
                datasourceId,
                request.tableNames(),
                converter.toHiddenColumns(roleId, datasourceId, request.hiddenColumns()),
                rows);
    }

    /** 旧接口只能缩减表范围，不能绕过完整保存为新表授予全部行。 */
    @Transactional
    @Override
    @RequirePermission(value = PermissionEnum.SYS_ROLE_GRANT, userId = "#actor.userId()")
    @OperationLog(value = "role.tables.update", userId = "#actor.userId()", resourceId = "#roleId")
    public void savePermissions(
            UserContextBo actor, Integer roleId, SaveTablePermissionRequest request) {
        lockGrantRole(roleId);
        var datasourceId = request.datasourceId();
        validateTables(datasourceId, request.tableNames());
        var current = roleTablePermissionMapper.selectByRoleAndDatasource(roleId, datasourceId);
        var revoked =
                current.stream()
                        .map(RoleTablePermissionPo::getTableName)
                        .collect(Collectors.toCollection(HashSet::new));
        if (!revoked.containsAll(request.tableNames()))
            throw BusinessErrorBuilder.forType(ErrorType.ROLE_TABLE_GRANT_REQUIRES_DATA_SCOPE)
                    .toException();
        // 只批量删除撤销项，保留表的行列明细不动，个别配置损坏也不阻塞其他表撤权。
        request.tableNames().forEach(revoked::remove);
        if (revoked.isEmpty()) return;
        var ids =
                current.stream()
                        .filter(table -> revoked.contains(table.getTableName()))
                        .map(RoleTablePermissionPo::getId)
                        .toList();
        roleTablePermissionMapper.deleteByIds(ids);
        roleHiddenColumnMapper.deleteByRoleAndTables(roleId, datasourceId, revoked);
        rowPermissions.deleteByRoleAndTables(roleId, datasourceId, revoked);
    }

    /** 确认表已获授权且列有效后，替换该角色在当前表上的隐藏列。 */
    @Transactional
    @Override
    @RequirePermission(value = PermissionEnum.SYS_ROLE_GRANT, userId = "#actor.userId()")
    @OperationLog(value = "role.columns.update", userId = "#actor.userId()", resourceId = "#roleId")
    public void saveColumnPermissions(
            UserContextBo actor, Integer roleId, SaveColumnPermissionRequest request) {
        lockGrantRole(roleId);
        boolean granted =
                roleTablePermissionMapper
                        .selectByRoleAndDatasource(roleId, request.datasourceId())
                        .stream()
                        .anyMatch(table -> table.getTableName().equals(request.tableName()));
        if (!granted) {
            throw BusinessErrorBuilder.forType(ErrorType.FORBIDDEN)
                    .message("Table is not granted.")
                    .toException();
        }
        var requestedColumns = Map.of(request.tableName(), request.columnNames());
        validateHiddenColumns(request.datasourceId(), requestedColumns);
        var columns = converter.toHiddenColumns(roleId, request.datasourceId(), requestedColumns);
        roleHiddenColumnMapper.deleteByRoleDatasourceAndTable(
                roleId, request.datasourceId(), request.tableName());
        if (!columns.isEmpty()) roleHiddenColumnMapper.insert(columns);
    }

    private void replaceDataScope(
            Integer roleId,
            Integer datasourceId,
            List<String> tableNames,
            List<RoleHiddenColumnPo> hiddenColumns,
            List<RoleRowPermissionPo> rows) {
        roleTablePermissionMapper.deleteByRoleAndDatasource(roleId, datasourceId);
        roleHiddenColumnMapper.deleteByRoleAndDatasource(roleId, datasourceId);
        rowPermissions.deleteByRoleAndDatasource(roleId, datasourceId);
        if (!tableNames.isEmpty()) {
            roleTablePermissionMapper.insert(
                    converter.toTablePermissionRows(roleId, datasourceId, tableNames));
        }
        if (!hiddenColumns.isEmpty()) roleHiddenColumnMapper.insert(hiddenColumns);
        if (!rows.isEmpty()) rowPermissions.insert(rows);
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
    private Map<String, List<ColumnInfo>> validateHiddenColumns(
            Integer datasourceId, Map<String, List<String>> requestedColumns) {
        var availableColumns =
                columnMetadata.selectByDatasourceId(datasourceId).stream()
                        .collect(Collectors.groupingBy(ColumnInfo::getTableName));
        requestedColumns.forEach(
                (table, columns) -> {
                    if (!availableColumns.getOrDefault(table, List.of()).stream()
                                    .map(ColumnInfo::getColumnName)
                                    .collect(Collectors.toSet())
                                    .containsAll(columns)
                            || new HashSet<>(columns).size() != columns.size()) {
                        throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                                .message("Unknown or duplicate columns.")
                                .toException();
                    }
                });
        return availableColumns;
    }

    @Override
    public List<ColumnPermissionBo> getColumnPermissions(Integer roleId, Integer datasourceId) {
        return converter.toColumnPermissions(
                roleHiddenColumnMapper.selectByRoleAndDatasource(roleId, datasourceId));
    }

    /** 复制源角色当前授权；过滤未知和仅限超级管理员的编码，并在目标角色记录新授权来源。 */
    @Transactional
    @Override
    @RequirePermission(value = PermissionEnum.SYS_ROLE_GRANT, userId = "#actor.userId()")
    public void copyGrants(UserContextBo actor, Integer sourceRoleId, Integer targetRoleId) {
        List<String> codes =
                mapper.selectCodes(sourceRoleId).stream()
                        .filter(
                                code ->
                                        PermissionEnum.fromCode(code)
                                                .filter(
                                                        permission ->
                                                                !permission.isSuperAdminOnly())
                                                .isPresent())
                        .distinct()
                        .sorted()
                        .toList();
        if (!codes.isEmpty()) {
            mapper.insert(converter.toCapabilityRows(targetRoleId, codes));
            RoleCapabilityLogPo log = new RoleCapabilityLogPo();
            log.setRoleId(targetRoleId);
            log.setOperatorName(actor.displayName());
            log.setBeforeCodes(List.of());
            log.setAfterCodes(codes);
            capabilityLogs.insert(log);
        }
        var sourceTables = roleTablePermissionMapper.selectByRoleId(sourceRoleId);
        if (!sourceTables.isEmpty()) {
            roleTablePermissionMapper.insert(
                    converter.copyTablePermissionRows(targetRoleId, sourceTables));
        }
        var copies =
                RowPermissionConverter.copyRows(
                        targetRoleId, sourceTables, rowPermissions.selectByRoleId(sourceRoleId));
        if (!copies.isEmpty()) rowPermissions.insert(copies);
        var sourceColumns = roleHiddenColumnMapper.selectByRoleId(sourceRoleId);
        if (!sourceColumns.isEmpty()) {
            roleHiddenColumnMapper.insert(converter.copyHiddenColumns(targetRoleId, sourceColumns));
        }
    }

    @Transactional
    @Override
    public void deleteByRoleId(Integer roleId) {
        mapper.deleteByRoleId(roleId);
        roleTablePermissionMapper.deleteByRoleId(roleId);
        roleHiddenColumnMapper.deleteByRoleId(roleId);
        rowPermissions.deleteByRoleId(roleId);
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
