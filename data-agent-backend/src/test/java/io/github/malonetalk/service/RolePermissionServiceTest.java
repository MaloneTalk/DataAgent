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
package io.github.malonetalk.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.github.malonetalk.aop.MethodPermissionAspect;
import io.github.malonetalk.aop.PermissionMethodAuthorizer;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.mapper.ColumnSemanticInfoMapper;
import io.github.malonetalk.mapper.RoleCapabilityLogMapper;
import io.github.malonetalk.mapper.RoleCapabilityMapper;
import io.github.malonetalk.mapper.RoleHiddenColumnMapper;
import io.github.malonetalk.mapper.RoleTablePermissionMapper;
import io.github.malonetalk.mapper.SysInviteCodeMapper;
import io.github.malonetalk.mapper.SysRoleMapper;
import io.github.malonetalk.mapper.SysUserMapper;
import io.github.malonetalk.mapper.TableInfoMapper;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.converter.RoleConverter;
import io.github.malonetalk.model.converter.UserConverter;
import io.github.malonetalk.model.dto.RoleDataScopeDto;
import io.github.malonetalk.model.dto.SaveColumnPermissionRequest;
import io.github.malonetalk.model.dto.SaveTablePermissionRequest;
import io.github.malonetalk.model.holder.UserContextHolder;
import io.github.malonetalk.model.po.ColumnInfo;
import io.github.malonetalk.model.po.RoleCapabilityLogPo;
import io.github.malonetalk.model.po.RoleCapabilityPo;
import io.github.malonetalk.model.po.RoleHiddenColumnPo;
import io.github.malonetalk.model.po.RoleTablePermissionPo;
import io.github.malonetalk.model.po.SysUserPo;
import io.github.malonetalk.model.po.TableInfo;
import io.github.malonetalk.service.permission.PermissionService;
import io.github.malonetalk.service.permission.RolePermissionService;
import io.github.malonetalk.service.permission.impl.PermissionServiceImpl;
import io.github.malonetalk.service.permission.impl.RolePermissionServiceImpl;
import io.github.malonetalk.service.permission.impl.SysRoleServiceImpl;
import java.sql.Connection;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class RolePermissionServiceTest {
    private final RoleCapabilityMapper capabilities = mock(RoleCapabilityMapper.class);
    private final RoleTablePermissionMapper tables = mock(RoleTablePermissionMapper.class);
    private final RoleHiddenColumnMapper columns = mock(RoleHiddenColumnMapper.class);
    private final TableInfoMapper tableMetadata = mock(TableInfoMapper.class);
    private final ColumnSemanticInfoMapper columnMetadata = mock(ColumnSemanticInfoMapper.class);
    private final SysRoleMapper roles = mock(SysRoleMapper.class);
    private final PermissionService permissions =
            new PermissionServiceImpl(
                    mock(SysUserMapper.class), capabilities, mock(UserConverter.class));
    private final RoleCapabilityLogMapper capabilityLogs = mock(RoleCapabilityLogMapper.class);
    private final RolePermissionService service =
            new RolePermissionServiceImpl(
                    tableMetadata,
                    columnMetadata,
                    capabilities,
                    tables,
                    columns,
                    roles,
                    Mappers.getMapper(RoleConverter.class),
                    capabilityLogs);

    @Test
    void everyGrantTypeUsesTheSameSuperAdminGuard() {
        var actor = UserContextBo.builder().userId(7).superAdmin(false).build();
        var users = mock(SysUserMapper.class);
        var stored = new SysUserPo();
        stored.setId(7);
        stored.setStatus(1);
        stored.setSuperAdmin(false);
        when(users.selectAuthProjection(7)).thenReturn(stored);
        var authorization =
                new PermissionServiceImpl(
                        users, capabilities, Mappers.getMapper(UserConverter.class));
        // 授权已由切面承担，此用例必须调用代理以验证非管理员在写入前被拒绝。
        var factory = new AspectJProxyFactory(service);
        factory.setProxyTargetClass(true);
        factory.addAspect(
                new MethodPermissionAspect(
                        new PermissionMethodAuthorizer(authorization, new UserContextHolder())));
        RolePermissionService authorizedService = factory.getProxy();
        assertThrows(
                BusinessException.class,
                () -> authorizedService.saveCapabilities(actor, 2, Set.of()));
        assertThrows(
                BusinessException.class,
                () ->
                        authorizedService.saveDataScope(
                                actor, 2, new RoleDataScopeDto(1, List.of(), Map.of())));
        assertThrows(
                BusinessException.class,
                () ->
                        authorizedService.savePermissions(
                                actor, 2, new SaveTablePermissionRequest(1, List.of())));
        assertThrows(
                BusinessException.class,
                () ->
                        authorizedService.saveColumnPermissions(
                                actor, 2, new SaveColumnPermissionRequest(1, "orders", List.of())));
        verifyNoInteractions(capabilities, tables, columns, roles);
    }

    @Test
    void emptyScopeStillRevokesGrants() {
        var actor = UserContextBo.builder().userId(1).superAdmin(true).build();
        when(roles.lockById(2)).thenReturn(2);
        when(capabilities.selectCodes(2)).thenReturn(List.of("analysis:chat:use"));
        service.saveCapabilities(actor, 2, Set.of());
        service.saveDataScope(actor, 2, new RoleDataScopeDto(1, List.of(), Map.of()));
        verify(capabilities).deleteByRoleId(2);
        verify(tables).deleteByRoleAndDatasource(2, 1);
        verify(columns).deleteByRoleAndDatasource(2, 1);
        verify(tables, never()).insert(anyCollection());
        verify(columns, never()).insert(anyCollection());
    }

    @Test
    void invalidCapabilitiesAreRejectedBeforeRemovingPreviousGrants() {
        var actor = UserContextBo.builder().userId(1).superAdmin(true).build();
        when(roles.lockById(2)).thenReturn(2);
        assertThrows(
                BusinessException.class,
                () -> service.saveCapabilities(actor, 2, Set.of("unknown")));
        assertThrows(
                BusinessException.class,
                () -> service.saveCapabilities(actor, 2, Set.of("sys:role:grant")));
        verify(capabilities, never()).deleteByRoleId(2);
    }

    @Test
    void everyPermissionExceptAuthorizationManagementCanBeGranted() {
        var actor = UserContextBo.builder().userId(1).superAdmin(true).build();
        when(roles.lockById(2)).thenReturn(2);
        Set<String> codes =
                Arrays.stream(PermissionEnum.values())
                        .filter(permission -> permission != PermissionEnum.SYS_ROLE_GRANT)
                        .map(PermissionEnum::getCode)
                        .collect(Collectors.toSet());

        service.saveCapabilities(actor, 2, codes);

        verify(capabilities).deleteByRoleId(2);
        verify(capabilities)
                .insert(
                        argThat(
                                (List<RoleCapabilityPo> rows) ->
                                        rows.stream()
                                                .map(RoleCapabilityPo::getPermissionCode)
                                                .collect(Collectors.toSet())
                                                .equals(codes)));
        verify(capabilityLogs)
                .insert(
                        argThat(
                                (RoleCapabilityLogPo log) ->
                                        log.getRoleId().equals(2)
                                                && log.getBeforeCodes().isEmpty()
                                                && log.getAfterCodes()
                                                        .equals(codes.stream().sorted().toList())));
    }

    @Test
    void roleDeletionCleansEveryGrantTypeBeforeDeletingTheRole() {
        when(roles.lockById(2)).thenReturn(2);
        SysUserMapper users = mock(SysUserMapper.class);
        when(users.selectCount(any())).thenReturn(0L);
        SysInviteCodeMapper invites = mock(SysInviteCodeMapper.class);
        when(invites.selectCount(any())).thenReturn(0L);
        var roleService =
                new SysRoleServiceImpl(roles, users, invites, mock(RoleConverter.class), service);
        roleService.delete(2, false);
        var order = inOrder(capabilities, tables, columns, roles);
        order.verify(capabilities).deleteByRoleId(2);
        order.verify(tables).deleteByRoleId(2);
        order.verify(columns).deleteByRoleId(2);
        order.verify(roles).deleteById(2);
    }

    @Test
    void legacyTableSavePreservesHiddenColumnsOfRetainedTables() {
        var actor = UserContextBo.builder().userId(1).superAdmin(true).build();
        when(roles.lockById(2)).thenReturn(2);
        TableInfo orderTable = new TableInfo();
        orderTable.setTableName("orders");
        when(tableMetadata.selectByDatasourceId(1)).thenReturn(List.of(orderTable));
        RoleHiddenColumnPo retained = new RoleHiddenColumnPo();
        retained.setRoleId(2);
        retained.setDatasourceId(1);
        retained.setTableName("orders");
        retained.setColumnName("phone");
        RoleHiddenColumnPo removed = new RoleHiddenColumnPo();
        removed.setTableName("removed");
        when(columns.selectByRoleAndDatasource(2, 1)).thenReturn(List.of(retained, removed));

        service.savePermissions(actor, 2, new SaveTablePermissionRequest(1, List.of("orders")));

        var order = inOrder(roles, tables, columns);
        order.verify(roles).lockById(2);
        order.verify(columns).selectByRoleAndDatasource(2, 1);
        order.verify(tables).deleteByRoleAndDatasource(2, 1);
        order.verify(columns).deleteByRoleAndDatasource(2, 1);
        order.verify(tables)
                .insert(
                        argThat(
                                (List<RoleTablePermissionPo> rows) ->
                                        rows.size() == 1
                                                && rows.get(0).getRoleId().equals(2)
                                                && rows.get(0).getDatasourceId().equals(1)
                                                && rows.get(0).getTableName().equals("orders")));
        order.verify(columns)
                .insert(
                        argThat(
                                (List<RoleHiddenColumnPo> rows) ->
                                        rows.size() == 1
                                                && rows.get(0).getRoleId().equals(2)
                                                && rows.get(0).getDatasourceId().equals(1)
                                                && rows.get(0).getTableName().equals("orders")
                                                && rows.get(0).getColumnName().equals("phone")));
    }

    @Test
    void legacyColumnSaveLeavesTableGrantsAndOtherTablesUntouched() {
        var actor = UserContextBo.builder().userId(1).superAdmin(true).build();
        when(roles.lockById(2)).thenReturn(2);
        RoleTablePermissionPo grant = new RoleTablePermissionPo();
        grant.setTableName("orders");
        when(tables.selectByRoleAndDatasource(2, 1)).thenReturn(List.of(grant));
        ColumnInfo phone = new ColumnInfo();
        phone.setTableName("orders");
        phone.setColumnName("phone");
        when(columnMetadata.selectByDatasourceId(1)).thenReturn(List.of(phone));

        service.saveColumnPermissions(
                actor, 2, new SaveColumnPermissionRequest(1, "orders", List.of("phone")));

        verify(columns).deleteByRoleDatasourceAndTable(2, 1, "orders");
        verify(columns)
                .insert(
                        argThat(
                                (List<RoleHiddenColumnPo> list) ->
                                        list.size() == 1
                                                && list.get(0).getRoleId().equals(2)
                                                && list.get(0).getDatasourceId().equals(1)
                                                && list.get(0).getTableName().equals("orders")
                                                && list.get(0).getColumnName().equals("phone")));
        verify(tables, never()).deleteByRoleAndDatasource(any(), any());
        verify(columns, never()).deleteByRoleAndDatasource(any(), any());
        verify(tables, never()).insert(anyCollection());
    }

    @Test
    void legacyColumnSaveRejectsUngrantedTablesBeforeWriting() {
        var actor = UserContextBo.builder().userId(1).superAdmin(true).build();
        when(roles.lockById(2)).thenReturn(2);
        assertThrows(
                BusinessException.class,
                () ->
                        service.saveColumnPermissions(
                                actor,
                                2,
                                new SaveColumnPermissionRequest(1, "orders", List.of("phone"))));
        verifyNoInteractions(columns);
    }

    @Test
    void crossTableFailureRollsBackTheServiceTransaction() throws Exception {
        var actor = UserContextBo.builder().userId(1).superAdmin(true).build();
        when(roles.lockById(2)).thenReturn(2);
        var dataSource = mock(javax.sql.DataSource.class);
        var connection = mock(Connection.class);
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.getAutoCommit()).thenReturn(true);
        when(columns.deleteByRoleAndDatasource(2, 1))
                .thenAnswer(
                        invocation -> {
                            assertTrue(
                                    TransactionSynchronizationManager.isActualTransactionActive());
                            throw new IllegalStateException("Hidden-column write failed");
                        });
        var factory = new ProxyFactory(service);
        factory.addAdvice(
                new TransactionInterceptor(
                        new DataSourceTransactionManager(dataSource),
                        new AnnotationTransactionAttributeSource()));
        var transactionalService = (RolePermissionService) factory.getProxy();

        assertThrows(
                IllegalStateException.class,
                () ->
                        transactionalService.saveDataScope(
                                actor, 2, new RoleDataScopeDto(1, List.of(), Map.of())));

        verify(tables).deleteByRoleAndDatasource(2, 1);
        verify(connection).rollback();
        verify(connection, never()).commit();
    }

    @Test
    void unchangedCapabilitiesDoNotWriteOrCreateALog() {
        var actor = UserContextBo.builder().userId(1).superAdmin(true).build();
        when(roles.lockById(2)).thenReturn(2);
        when(capabilities.selectCodes(2)).thenReturn(List.of("analysis:chat:use"));

        service.saveCapabilities(actor, 2, Set.of("analysis:chat:use"));

        verify(capabilities, never()).deleteByRoleId(any());
        verify(capabilities, never()).insert(anyCollection());
        verifyNoInteractions(capabilityLogs);
    }

    @Test
    void capabilityLogFailureRollsBackPermissionChanges() throws Exception {
        var actor = UserContextBo.builder().userId(1).superAdmin(true).build();
        when(roles.lockById(2)).thenReturn(2);
        when(capabilities.selectCodes(2)).thenReturn(List.of("analysis:chat:use"));
        var dataSource = mock(javax.sql.DataSource.class);
        var connection = mock(Connection.class);
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.getAutoCommit()).thenReturn(true);
        doAnswer(
                        invocation -> {
                            assertTrue(
                                    TransactionSynchronizationManager.isActualTransactionActive());
                            throw new IllegalStateException("Audit insert failed");
                        })
                .when(capabilityLogs)
                .insert(any(RoleCapabilityLogPo.class));
        var factory = new ProxyFactory(service);
        factory.addAdvice(
                new TransactionInterceptor(
                        new DataSourceTransactionManager(dataSource),
                        new AnnotationTransactionAttributeSource()));
        var transactionalService = (RolePermissionService) factory.getProxy();

        assertThrows(
                IllegalStateException.class,
                () -> transactionalService.saveCapabilities(actor, 2, Set.of("sys:role:read")));

        verify(capabilities).deleteByRoleId(2);
        verify(capabilities)
                .insert(
                        argThat(
                                (List<RoleCapabilityPo> rows) ->
                                        rows.size() == 1
                                                && "sys:role:read"
                                                        .equals(rows.get(0).getPermissionCode())));
        verify(connection).rollback();
        verify(connection, never()).commit();
    }
}
