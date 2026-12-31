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
package io.github.malonetalk.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.mapper.SysRoleMapper;
import io.github.malonetalk.mapper.SysUserMapper;
import io.github.malonetalk.model.bo.BatchCreatedUserBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.converter.BatchUserConverter;
import io.github.malonetalk.model.converter.UserConverter;
import io.github.malonetalk.model.dto.BatchCreateUserDto;
import io.github.malonetalk.model.po.SysUserPo;
import io.github.malonetalk.service.permission.PermissionService;
import io.github.malonetalk.service.permission.ThirdPartyIdentityService;
import io.github.malonetalk.service.permission.impl.SysUserServiceImpl;
import io.github.malonetalk.spi.lock.KeyedLock;
import io.github.malonetalk.utils.PasswordUtils;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.support.TransactionTemplate;

class SysUserServiceImplTest {

    private final SysUserMapper userMapper = mock(SysUserMapper.class);
    private final SysRoleMapper roleMapper = mock(SysRoleMapper.class);
    private final PermissionService permissions = mock(PermissionService.class);
    private final UserConverter converter = Mappers.getMapper(UserConverter.class);
    private final SysUserServiceImpl service =
            new SysUserServiceImpl(
                    userMapper,
                    roleMapper,
                    converter,
                    new BatchUserConverter(),
                    permissions,
                    mock(ThirdPartyIdentityService.class),
                    mock(KeyedLock.class),
                    mock(TransactionTemplate.class));
    private final UserContextBo actor = UserContextBo.builder().userId(1).superAdmin(false).build();

    @BeforeEach
    void initializeTableInfo() {
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), ""), SysUserPo.class);
    }

    @Test
    void batchCreateRequiresRolePermissionAndInsertsHashedLocalUsers() {
        when(roleMapper.lockById(2)).thenReturn(2);
        when(userMapper.selectList(any())).thenReturn(List.of());
        AtomicReference<List<SysUserPo>> inserted = new AtomicReference<>();
        when(userMapper.insert(anyList()))
                .thenAnswer(
                        invocation -> {
                            inserted.set(invocation.getArgument(0));
                            return List.of();
                        });

        List<BatchCreatedUserBo> result =
                service.batchCreate(
                        actor,
                        new BatchCreateUserDto(
                                2,
                                "GENERATED",
                                "analyst_",
                                2,
                                "分析员",
                                null,
                                "PREFIX",
                                null,
                                "Init@2026_"));

        verify(permissions).require(actor, PermissionEnum.SYS_USER_ASSIGN_ROLE);
        verify(roleMapper).lockById(2);
        assertEquals(2, result.size());
        List<SysUserPo> rows = inserted.get();
        assertNotNull(rows);
        assertEquals(2, rows.size());
        assertEquals("analyst_01", rows.get(0).getUsername());
        assertEquals("分析员01", rows.get(0).getDisplayName());
        assertEquals(2, rows.get(0).getRoleId());
        assertEquals(1, rows.get(0).getStatus());
        assertFalse(rows.get(0).getSuperAdmin());
        assertTrue(rows.get(0).getPasswordHash().startsWith("$2"));
        assertTrue(
                PasswordUtils.verify(
                        result.get(0).initialPassword(), rows.get(0).getPasswordHash()));
        assertTrue(result.get(0).initialPassword().startsWith("Init@2026_"));
    }

    @Test
    void batchCreateWithUnassignedRoleSkipsRolePermissionAndLock() {
        when(userMapper.selectList(any())).thenReturn(List.of());
        when(userMapper.insert(anyList())).thenAnswer(invocation -> List.of());

        List<BatchCreatedUserBo> result =
                service.batchCreate(
                        actor,
                        new BatchCreateUserDto(
                                0,
                                "LIST",
                                null,
                                null,
                                null,
                                List.of(new BatchCreateUserDto.Account("alice", null)),
                                "UNIFORM",
                                "Init@2026",
                                null));

        assertEquals(1, result.size());
        assertEquals("alice", result.get(0).username());
        verifyNoInteractions(permissions, roleMapper);
    }

    @Test
    void batchCreateRejectsExistingLocalUsernameWithoutInserting() {
        when(roleMapper.lockById(2)).thenReturn(2);
        SysUserPo existing = new SysUserPo();
        existing.setUsername("analyst_01");
        when(userMapper.selectList(any())).thenReturn(List.of(existing));

        BusinessException exception =
                assertThrows(
                        BusinessException.class,
                        () ->
                                service.batchCreate(
                                        actor,
                                        new BatchCreateUserDto(
                                                2,
                                                "GENERATED",
                                                "analyst_",
                                                1,
                                                null,
                                                null,
                                                "UNIFORM",
                                                "Init@2026",
                                                null)));

        assertEquals(ErrorCode.USERNAME_ALREADY_EXISTS, exception.getErrorCode());
        verify(userMapper, never()).insert(anyList());
    }

    @Test
    void batchUpdateStatusUpdatesOnlyUsersNotAlreadyAtTargetStatus() {
        SysUserPo enabled = user(1, 1, false);
        SysUserPo disabled = user(2, 0, false);
        when(userMapper.selectByIds(List.of(1, 2))).thenReturn(List.of(enabled, disabled));
        when(userMapper.update(any())).thenReturn(1);

        int updated = service.batchUpdateStatus(actor, List.of(1, 2, 2), 1);

        assertEquals(1, updated);
        verify(userMapper).selectByIds(List.of(1, 2));
        verify(userMapper).update(any());
    }

    @Test
    void batchUpdateStatusSkipsUpdateWhenAllUsersAlreadyAtTargetStatus() {
        SysUserPo enabled = user(1, 1, false);
        when(userMapper.selectByIds(List.of(1))).thenReturn(List.of(enabled));

        int updated = service.batchUpdateStatus(actor, List.of(1), 1);

        assertEquals(0, updated);
        verify(userMapper, never()).update(any());
    }

    @Test
    void batchUpdateStatusProtectsSuperAdminAndRejectsInvalidInput() {
        SysUserPo superAdmin = user(9, 0, true);
        when(userMapper.selectByIds(List.of(9))).thenReturn(List.of(superAdmin));

        assertEquals(
                ErrorCode.FORBIDDEN,
                assertThrows(
                                BusinessException.class,
                                () -> service.batchUpdateStatus(actor, List.of(9), 1))
                        .getErrorCode());
        verify(userMapper, never()).update(any());

        assertEquals(
                ErrorCode.BAD_REQUEST,
                assertThrows(
                                BusinessException.class,
                                () -> service.batchUpdateStatus(actor, List.of(), 1))
                        .getErrorCode());
        assertEquals(
                ErrorCode.BAD_REQUEST,
                assertThrows(
                                BusinessException.class,
                                () -> service.batchUpdateStatus(actor, List.of(9), 2))
                        .getErrorCode());
    }

    @Test
    void batchUpdateStatusRejectsMissingUser() {
        when(userMapper.selectByIds(List.of(1, 2))).thenReturn(List.of(user(1, 1, false)));

        assertEquals(
                ErrorCode.RESOURCE_NOT_FOUND,
                assertThrows(
                                BusinessException.class,
                                () -> service.batchUpdateStatus(actor, List.of(1, 2), 0))
                        .getErrorCode());
        verify(userMapper, never()).update(any());
    }

    private SysUserPo user(int id, int status, boolean superAdmin) {
        SysUserPo user = new SysUserPo();
        user.setId(id);
        user.setStatus(status);
        user.setSuperAdmin(superAdmin);
        return user;
    }

    @Test
    void createRegisteredUserInsertsEnabledLocalUser() {
        when(roleMapper.lockById(2)).thenReturn(2);
        when(userMapper.selectOne(any())).thenReturn(null);
        when(userMapper.insert(any(SysUserPo.class))).thenReturn(1);

        var user = service.createRegisteredUser(2, "alice", "Init@2026", "Alice");

        ArgumentCaptor<SysUserPo> inserted = ArgumentCaptor.forClass(SysUserPo.class);
        verify(userMapper).insert(inserted.capture());
        SysUserPo row = inserted.getValue();
        assertEquals("alice", row.getUsername());
        assertEquals("Alice", row.getDisplayName());
        assertEquals(2, row.getRoleId());
        assertEquals(1, row.getStatus());
        assertFalse(row.getSuperAdmin());
        assertTrue(PasswordUtils.verify("Init@2026", row.getPasswordHash()));
        assertEquals("alice", user.getUsername());
    }

    @Test
    void createRegisteredUserRejectsInvalidRoleMissingRoleAndDuplicateUsername() {
        assertEquals(
                ErrorCode.BAD_REQUEST,
                assertThrows(
                                BusinessException.class,
                                () ->
                                        service.createRegisteredUser(
                                                0, "alice", "Init@2026", "Alice"))
                        .getErrorCode());
        verifyNoInteractions(userMapper, roleMapper);

        when(roleMapper.lockById(2)).thenReturn(null);
        assertEquals(
                ErrorCode.RESOURCE_NOT_FOUND,
                assertThrows(
                                BusinessException.class,
                                () ->
                                        service.createRegisteredUser(
                                                2, "alice", "Init@2026", "Alice"))
                        .getErrorCode());
        verify(userMapper, never()).selectOne(any());

        when(roleMapper.lockById(2)).thenReturn(2);
        SysUserPo existing = new SysUserPo();
        existing.setUsername("alice");
        when(userMapper.selectOne(any())).thenReturn(existing);
        assertEquals(
                ErrorCode.USERNAME_ALREADY_EXISTS,
                assertThrows(
                                BusinessException.class,
                                () ->
                                        service.createRegisteredUser(
                                                2, "alice", "Init@2026", "Alice"))
                        .getErrorCode());
        verify(userMapper, never()).insert(any(SysUserPo.class));
    }
}
