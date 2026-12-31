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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.mapper.SysInviteCodeMapper;
import io.github.malonetalk.mapper.SysRoleMapper;
import io.github.malonetalk.model.bo.InviteCodeBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.converter.InviteCodeConverter;
import io.github.malonetalk.model.dto.InviteCodeCreateDto;
import io.github.malonetalk.model.dto.InviteCodePageQuery;
import io.github.malonetalk.model.po.SysInviteCodePo;
import io.github.malonetalk.model.po.SysRolePo;
import io.github.malonetalk.service.permission.PermissionService;
import io.github.malonetalk.service.permission.impl.InviteCodeServiceImpl;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;

class InviteCodeServiceImplTest {

    private final SysInviteCodeMapper inviteMapper = mock(SysInviteCodeMapper.class);
    private final SysRoleMapper roleMapper = mock(SysRoleMapper.class);
    private final PermissionService permissions = mock(PermissionService.class);
    private final InviteCodeServiceImpl service =
            new InviteCodeServiceImpl(
                    inviteMapper,
                    roleMapper,
                    Mappers.getMapper(InviteCodeConverter.class),
                    permissions);
    private final UserContextBo actor = UserContextBo.builder().userId(1).superAdmin(true).build();

    @BeforeEach
    void initializeTableInfo() {
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), ""), SysInviteCodePo.class);
    }

    @Test
    void createGeneratesEnabledInviteForLockedRole() {
        SysRolePo role = role(2, "分析师");
        when(roleMapper.lockById(2)).thenReturn(2);
        when(roleMapper.selectById(2)).thenReturn(role);
        when(inviteMapper.insert(any(SysInviteCodePo.class))).thenReturn(1);
        LocalDateTime started = LocalDateTime.now();

        InviteCodeBo result = service.create(actor, new InviteCodeCreateDto(2, 5, 30));

        ArgumentCaptor<SysInviteCodePo> inserted = ArgumentCaptor.forClass(SysInviteCodePo.class);
        verify(inviteMapper).insert(inserted.capture());
        LocalDateTime ended = LocalDateTime.now();
        SysInviteCodePo invite = inserted.getValue();
        assertEquals(16, invite.getCode().length());
        assertTrue(invite.getCode().matches("[0-9A-Za-z]{16}"));
        assertEquals(2, invite.getRoleId());
        assertEquals(5, invite.getMaxUses());
        assertEquals(0, invite.getUsedCount());
        assertTrue(invite.getExpireTime().isAfter(started.plusDays(30).minusSeconds(1)));
        assertTrue(invite.getExpireTime().isBefore(ended.plusDays(30).plusSeconds(1)));
        assertEquals(1, invite.getStatus());
        assertEquals("分析师", result.roleName());
    }

    @Test
    void createWithZeroExpiryDaysPersistsNeverExpiringInvite() {
        when(roleMapper.lockById(2)).thenReturn(2);
        when(roleMapper.selectById(2)).thenReturn(role(2, "分析师"));
        when(inviteMapper.insert(any(SysInviteCodePo.class))).thenReturn(1);

        service.create(actor, new InviteCodeCreateDto(2, 1, 0));

        ArgumentCaptor<SysInviteCodePo> inserted = ArgumentCaptor.forClass(SysInviteCodePo.class);
        verify(inviteMapper).insert(inserted.capture());
        assertEquals(null, inserted.getValue().getExpireTime());
    }

    @Test
    void createRejectsInvalidExpiryDaysBeforePersisting() {
        BusinessException negative =
                assertThrows(
                        BusinessException.class,
                        () -> service.create(actor, new InviteCodeCreateDto(2, 5, -1)));
        BusinessException tooLong =
                assertThrows(
                        BusinessException.class,
                        () -> service.create(actor, new InviteCodeCreateDto(2, 5, 3651)));

        assertEquals(ErrorCode.BAD_REQUEST, negative.getErrorCode());
        assertEquals(ErrorCode.BAD_REQUEST, tooLong.getErrorCode());
        verifyNoInteractions(inviteMapper, roleMapper);
    }

    @Test
    void consumeByCodeUsesCasAndLocksRoleBeforeUpdatingInvite() {
        SysInviteCodePo invite = invite(1, "code-1", 2, 3, 1, 1);
        when(inviteMapper.selectOne(any())).thenReturn(invite);
        when(roleMapper.lockById(2)).thenReturn(2);
        when(inviteMapper.update(any())).thenReturn(1);
        when(roleMapper.selectById(2)).thenReturn(role(2, "分析师"));

        InviteCodeBo result = service.consumeByCode("code-1");

        assertEquals(2, result.roleId());
        assertEquals("分析师", result.roleName());
        var order = inOrder(inviteMapper, roleMapper);
        order.verify(inviteMapper).selectOne(any());
        order.verify(roleMapper).lockById(2);
        order.verify(inviteMapper).update(any());
    }

    @Test
    void consumeByCodeRejectsDisabledExpiredAndExhaustedInvitesWithoutWriting() {
        SysInviteCodePo disabled = invite(1, "disabled", 2, 1, 0, 0);
        SysInviteCodePo expired = invite(2, "expired", 2, 1, 0, 1);
        expired.setExpireTime(LocalDateTime.now().minusMinutes(1));
        SysInviteCodePo exhausted = invite(3, "exhausted", 2, 1, 1, 1);

        for (SysInviteCodePo invite : List.of(disabled, expired, exhausted)) {
            when(inviteMapper.selectOne(any())).thenReturn(invite);
            BusinessException exception =
                    assertThrows(
                            BusinessException.class, () -> service.consumeByCode(invite.getCode()));
            assertEquals(ErrorCode.INVITE_CODE_INVALID, exception.getErrorCode());
        }
        verifyNoInteractions(roleMapper);
        verify(inviteMapper, never()).update(any());
    }

    @Test
    void consumeByCodeRejectsUnknownCodeAndMissingRole() {
        when(inviteMapper.selectOne(any())).thenReturn(null);
        assertEquals(
                ErrorCode.INVITE_CODE_INVALID,
                assertThrows(BusinessException.class, () -> service.consumeByCode("missing"))
                        .getErrorCode());

        SysInviteCodePo invite = invite(1, "code-1", 2, 1, 0, 1);
        when(inviteMapper.selectOne(any())).thenReturn(invite);
        when(roleMapper.lockById(2)).thenReturn(null);
        assertEquals(
                ErrorCode.INVITE_CODE_INVALID,
                assertThrows(BusinessException.class, () -> service.consumeByCode("code-1"))
                        .getErrorCode());
        verify(inviteMapper, never()).update(any());
    }

    @Test
    void consumeByCodeRejectsCasConflict() {
        SysInviteCodePo invite = invite(1, "code-1", 2, 3, 1, 1);
        when(inviteMapper.selectOne(any())).thenReturn(invite);
        when(roleMapper.lockById(2)).thenReturn(2);
        when(inviteMapper.update(any())).thenReturn(0);

        BusinessException exception =
                assertThrows(BusinessException.class, () -> service.consumeByCode("code-1"));

        assertEquals(ErrorCode.INVITE_CODE_USAGE_CONFLICT, exception.getErrorCode());
        assertTrue(exception.getMessage().contains("重试"));
    }

    @Test
    void updateStatusEnablingRequiresRoleAssignmentPermissionAndExistingRole() {
        SysInviteCodePo invite = invite(1, "code-1", 2, 1, 0, 0);
        when(inviteMapper.selectById(1)).thenReturn(invite);
        when(roleMapper.lockById(2)).thenReturn(2);

        service.updateStatus(actor, 1, 1);

        verify(permissions).require(actor, PermissionEnum.SYS_USER_ASSIGN_ROLE);
        verify(roleMapper).lockById(2);
        ArgumentCaptor<SysInviteCodePo> patch = ArgumentCaptor.forClass(SysInviteCodePo.class);
        verify(inviteMapper).updateById(patch.capture());
        assertEquals(1, patch.getValue().getId());
        assertEquals(1, patch.getValue().getStatus());
    }

    @Test
    void updateStatusEnablingFailsWhenInviteRoleIsMissing() {
        SysInviteCodePo invite = invite(1, "code-1", 2, 1, 0, 0);
        when(inviteMapper.selectById(1)).thenReturn(invite);
        when(roleMapper.lockById(2)).thenReturn(null);

        BusinessException exception =
                assertThrows(BusinessException.class, () -> service.updateStatus(actor, 1, 1));

        assertEquals(ErrorCode.RESOURCE_NOT_FOUND, exception.getErrorCode());
        verify(inviteMapper, never()).updateById(any(SysInviteCodePo.class));
    }

    @Test
    void updateStatusDisablingOnlyRequiresInviteManagementPermission() {
        SysInviteCodePo invite = invite(1, "code-1", 2, 1, 0, 1);
        when(inviteMapper.selectById(1)).thenReturn(invite);

        service.updateStatus(actor, 1, 0);

        verifyNoInteractions(permissions, roleMapper);
        ArgumentCaptor<SysInviteCodePo> patch = ArgumentCaptor.forClass(SysInviteCodePo.class);
        verify(inviteMapper).updateById(patch.capture());
        assertEquals(0, patch.getValue().getStatus());
    }

    @Test
    void pageReturnsRoleNameAndFiltersByRoleAndStatus() {
        SysInviteCodePo invite = invite(1, "code-1", 2, 1, 0, 1);
        Page<SysInviteCodePo> page = new Page<>(1, 20);
        page.setRecords(List.of(invite));
        page.setTotal(1);
        when(inviteMapper.selectPage(any(), any())).thenReturn(page);
        when(roleMapper.selectAll()).thenReturn(List.of(role(2, "分析师")));

        var result = service.page(new InviteCodePageQuery(1, 20, "desc", 2, 1));

        assertNotNull(result);
        assertEquals(1, result.getTotal());
        assertEquals("分析师", result.getRecords().get(0).roleName());
    }

    private SysInviteCodePo invite(
            int id, String code, int roleId, int maxUses, int usedCount, int status) {
        SysInviteCodePo invite = new SysInviteCodePo();
        invite.setId(id);
        invite.setCode(code);
        invite.setRoleId(roleId);
        invite.setMaxUses(maxUses);
        invite.setUsedCount(usedCount);
        invite.setExpireTime(LocalDateTime.now().plusDays(1));
        invite.setStatus(status);
        return invite;
    }

    private SysRolePo role(int id, String name) {
        SysRolePo role = new SysRolePo();
        role.setId(id);
        role.setName(name);
        return role;
    }
}
