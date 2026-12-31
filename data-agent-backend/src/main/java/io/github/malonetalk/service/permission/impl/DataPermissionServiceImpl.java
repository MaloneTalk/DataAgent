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
package io.github.malonetalk.service.permission.impl;

import static io.github.malonetalk.utils.SemanticUtils.normalizeIdentifier;

import io.github.malonetalk.enums.Status;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.mapper.RoleHiddenColumnMapper;
import io.github.malonetalk.mapper.RoleTablePermissionMapper;
import io.github.malonetalk.model.bo.DataPermissionScopeBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.converter.RowPermissionConverter;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.model.po.RoleTablePermissionPo;
import io.github.malonetalk.service.datasource.DatasourceQueryService;
import io.github.malonetalk.service.datasource.TableAvailabilityService;
import io.github.malonetalk.service.permission.DataPermissionService;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DataPermissionServiceImpl implements DataPermissionService {
    private final RoleTablePermissionMapper tables;
    private final RoleHiddenColumnMapper columns;
    private final DatasourceQueryService datasources;
    private final TableAvailabilityService csvAccess;
    private final RowPermissionConverter rowConverter;

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    @Override
    public DataPermissionScopeBo loadScope(UserContextBo user, Integer datasourceId) {
        return availableScope(user, datasourceId, false);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    @Override
    public DataPermissionScopeBo loadSqlScope(UserContextBo user, Integer datasourceId) {
        return availableScope(user, datasourceId, true);
    }

    private DataPermissionScopeBo availableScope(
            UserContextBo user, Integer datasourceId, boolean withPolicies) {
        return datasources
                .findById(datasourceId)
                .map(
                        datasource ->
                                csvAccess.restrict(
                                        datasource, grantedScope(user, datasourceId, withPolicies)))
                .orElseGet(() -> new DataPermissionScopeBo(false, Map.of(), Map.of()));
    }

    /** Role grants for management operations; analysis must use loadScope to enforce CSV readiness. */
    @Override
    public DataPermissionScopeBo loadGrantedScope(UserContextBo user, Integer datasourceId) {
        return grantedScope(user, datasourceId, false);
    }

    private DataPermissionScopeBo grantedScope(
            UserContextBo user, Integer datasourceId, boolean withPolicies) {
        if (Boolean.TRUE.equals(user.superAdmin()))
            return new DataPermissionScopeBo(true, Map.of(), Map.of());
        if (user.roleId() == null || user.roleId() <= 0)
            return new DataPermissionScopeBo(false, Map.of(), Map.of());
        if (withPolicies) {
            return rowConverter.sqlScope(
                    tables.selectWithPolicies(user.roleId(), Optional.of(datasourceId)),
                    hiddenByTable(user, datasourceId));
        }
        var granted =
                tables.selectByRoleAndDatasource(user.roleId(), datasourceId).stream()
                        .collect(
                                Collectors.toMap(
                                        p -> normalizeIdentifier(p.getTableName()),
                                        RoleTablePermissionPo::getTableName));
        return new DataPermissionScopeBo(false, granted, hiddenByTable(user, datasourceId));
    }

    /** Returns the granted physical name, never the client-supplied spelling. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    @Override
    public String requireTable(UserContextBo user, Integer datasourceId, String table) {
        return availableScope(user, datasourceId, false).requireTable(table);
    }

    @Override
    public boolean canDatasource(UserContextBo user, Integer datasourceId) {
        return Boolean.TRUE.equals(user.superAdmin())
                || user.roleId() != null
                        && user.roleId() > 0
                        && !tables.selectByRoleAndDatasource(user.roleId(), datasourceId).isEmpty();
    }

    /**
     * 返回用户当前可用的数据源 ID。
     *
     * <p>超级管理员返回全部启用数据源；普通用户返回角色有表授权且启用的数据源。
     */
    @Override
    public Set<Integer> accessibleDatasourceIds(UserContextBo user) {
        if (Boolean.TRUE.equals(user.superAdmin())) {
            return datasources.findByStatus(Status.ACTIVE.getCode()).stream()
                    .map(DatasourcePo::getId)
                    .collect(Collectors.toUnmodifiableSet());
        }
        if (user.roleId() == null || user.roleId() <= 0) {
            return Set.of();
        }
        Set<Integer> granted =
                tables.selectByRoleId(user.roleId()).stream()
                        .map(RoleTablePermissionPo::getDatasourceId)
                        .collect(Collectors.toSet());
        return datasources.findActiveByIds(granted).stream()
                .map(DatasourcePo::getId)
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public void requireDatasource(UserContextBo user, Integer datasourceId) {
        if (!canDatasource(user, datasourceId))
            throw BusinessErrorBuilder.forType(ErrorType.FORBIDDEN)
                    .message("Datasource access denied.")
                    .toException();
    }

    /** Checks both the conversation scope and current grants before returning an active datasource. */
    @Override
    public DatasourcePo requireActiveDatasource(
            UserContextBo user, Integer datasourceId, Collection<Integer> allowedDatasourceIds) {
        if (!allowedDatasourceIds.contains(datasourceId)) {
            throw BusinessErrorBuilder.forType(ErrorType.FORBIDDEN)
                    .message("Datasource access denied.")
                    .toException();
        }
        requireDatasource(user, datasourceId);
        DatasourcePo datasource = datasources.requireById(datasourceId);
        if (!Status.ACTIVE.getCode().equals(datasource.getStatus())) {
            throw BusinessErrorBuilder.forType(ErrorType.BOUND_DATASOURCE_UNAVAILABLE)
                    .message("Datasource is not active: " + datasourceId)
                    .toException();
        }
        return datasource;
    }

    private Map<String, Set<String>> hiddenByTable(UserContextBo user, Integer datasourceId) {
        if (Boolean.TRUE.equals(user.superAdmin())) return Map.of();
        return columns.selectByRoleAndDatasource(user.roleId(), datasourceId).stream()
                .collect(
                        Collectors.groupingBy(
                                p -> normalizeIdentifier(p.getTableName()),
                                Collectors.mapping(
                                        p -> normalizeIdentifier(p.getColumnName()),
                                        Collectors.toSet())));
    }

    @Override
    public Optional<Integer> roleScope(UserContextBo user) {
        return Boolean.TRUE.equals(user.superAdmin())
                ? Optional.empty()
                : Optional.ofNullable(user.roleId()).or(() -> Optional.of(0));
    }
}
