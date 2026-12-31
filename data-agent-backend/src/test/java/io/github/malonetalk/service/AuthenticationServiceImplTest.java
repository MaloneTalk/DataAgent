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

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.github.malonetalk.model.bo.InviteCodeBo;
import io.github.malonetalk.model.bo.SysUserBo;
import io.github.malonetalk.model.converter.UserConverter;
import io.github.malonetalk.model.dto.RegisterDto;
import io.github.malonetalk.service.permission.InviteCodeService;
import io.github.malonetalk.service.permission.PermissionService;
import io.github.malonetalk.service.permission.SysRoleService;
import io.github.malonetalk.service.permission.SysUserService;
import io.github.malonetalk.service.permission.impl.AuthenticationServiceImpl;
import io.github.malonetalk.service.permission.impl.LoginAttemptLimiter;
import io.github.malonetalk.utils.JwtUtils;
import org.junit.jupiter.api.Test;

class AuthenticationServiceImplTest {

    private final SysUserService users = mock(SysUserService.class);
    private final SysRoleService roles = mock(SysRoleService.class);
    private final InviteCodeService inviteCodes = mock(InviteCodeService.class);
    private final PermissionService permissions = mock(PermissionService.class);
    private final JwtUtils jwtUtil = mock(JwtUtils.class);
    private final LoginAttemptLimiter limiter = mock(LoginAttemptLimiter.class);
    private final AuthenticationServiceImpl service =
            new AuthenticationServiceImpl(
                    users,
                    roles,
                    inviteCodes,
                    permissions,
                    jwtUtil,
                    mock(UserConverter.class),
                    limiter,
                    mock(io.github.malonetalk.spi.lock.KeyedLock.class));

    @Test
    void registerConsumesInviteThenCreatesUserWithoutIssuingToken() {
        InviteCodeBo invite = new InviteCodeBo(5, "INV", 2, "分析师", 1, 0, null, 1, null);
        SysUserBo user = SysUserBo.builder().id(9).username("alice").roleId(2).status(1).build();
        when(inviteCodes.consumeByCode("INV")).thenReturn(invite);
        when(users.createRegisteredUser(2, "alice", "Init@2026", "Alice")).thenReturn(user);

        var result = service.register(new RegisterDto("INV", "alice", "Init@2026", "Alice"));

        assertSame(user, result);
        var order = inOrder(inviteCodes, users);
        order.verify(inviteCodes).consumeByCode("INV");
        order.verify(users).createRegisteredUser(2, "alice", "Init@2026", "Alice");
        verifyNoInteractions(jwtUtil, permissions);
    }
}
