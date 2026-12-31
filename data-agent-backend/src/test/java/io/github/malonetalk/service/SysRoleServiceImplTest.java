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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.mapper.SysInviteCodeMapper;
import io.github.malonetalk.mapper.SysRoleMapper;
import io.github.malonetalk.mapper.SysUserMapper;
import io.github.malonetalk.model.converter.RoleConverter;
import io.github.malonetalk.model.po.SysInviteCodePo;
import io.github.malonetalk.model.po.SysRolePo;
import io.github.malonetalk.model.po.SysUserPo;
import io.github.malonetalk.service.permission.RolePermissionService;
import io.github.malonetalk.service.permission.impl.SysRoleServiceImpl;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SysRoleServiceImplTest {

    private final SysRoleMapper roles = mock(SysRoleMapper.class);
    private final SysUserMapper users = mock(SysUserMapper.class);
    private final SysInviteCodeMapper invites = mock(SysInviteCodeMapper.class);
    private final RolePermissionService permissions = mock(RolePermissionService.class);
    private final SysRoleServiceImpl service =
            new SysRoleServiceImpl(roles, users, invites, mock(RoleConverter.class), permissions);

    @BeforeEach
    void initializeTableInfo() {
        var assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, SysUserPo.class);
        TableInfoHelper.initTableInfo(assistant, SysInviteCodePo.class);
    }

    @Test
    void countActiveInviteCodesReturnsCountOrRejectsMissingRole() {
        SysRolePo role = new SysRolePo();
        role.setId(2);
        when(roles.selectById(2)).thenReturn(role);
        when(invites.selectCount(any())).thenReturn(3L);

        assertEquals(3L, service.countActiveInviteCodes(2));

        assertEquals(
                ErrorCode.RESOURCE_NOT_FOUND,
                assertThrows(BusinessException.class, () -> service.countActiveInviteCodes(3))
                        .getErrorCode());
    }

    @Test
    void deleteStillRejectsRolesReferencedByUsersBeforeTouchingInvites() {
        when(roles.lockById(2)).thenReturn(2);
        when(users.selectCount(any())).thenReturn(1L);

        assertEquals(
                ErrorCode.ROLE_REFERENCED_BY_USERS,
                assertThrows(BusinessException.class, () -> service.delete(2, true))
                        .getErrorCode());

        verifyNoInteractions(invites, permissions);
        verify(roles, never()).deleteById(2);
    }

    @Test
    void deleteRejectsActiveInvitesWithoutConfirmation() {
        when(roles.lockById(2)).thenReturn(2);
        when(users.selectCount(any())).thenReturn(0L);
        when(invites.selectCount(any())).thenReturn(2L);

        assertEquals(
                ErrorCode.ROLE_HAS_ACTIVE_INVITE_CODES,
                assertThrows(BusinessException.class, () -> service.delete(2, false))
                        .getErrorCode());

        verify(invites, never()).update(any());
        verifyNoInteractions(permissions);
        verify(roles, never()).deleteById(2);
    }

    @Test
    void deleteDisablesActiveInvitesAndCleansGrantsWhenConfirmed() {
        when(roles.lockById(2)).thenReturn(2);
        when(users.selectCount(any())).thenReturn(0L);
        when(invites.selectCount(any())).thenReturn(2L);
        when(invites.update(any())).thenReturn(2);

        service.delete(2, true);

        var order = inOrder(roles, users, invites, permissions);
        order.verify(roles).lockById(2);
        order.verify(users).selectCount(any());
        order.verify(invites).selectCount(any());
        order.verify(invites).update(any());
        order.verify(permissions).deleteByRoleId(2);
        order.verify(roles).deleteById(2);
    }

    @Test
    void deleteWithoutActiveInvitesSkipsInviteUpdate() {
        when(roles.lockById(2)).thenReturn(2);
        when(users.selectCount(any())).thenReturn(0L);
        when(invites.selectCount(any())).thenReturn(0L);

        service.delete(2, false);

        verify(invites, never()).update(any());
        verify(permissions).deleteByRoleId(2);
        verify(roles).deleteById(2);
    }
}
