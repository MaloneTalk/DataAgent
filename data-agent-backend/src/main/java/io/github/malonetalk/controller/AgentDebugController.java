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
package io.github.malonetalk.controller;

import io.github.malonetalk.annotation.RequirePermission;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.model.converter.SessionDebugConverter;
import io.github.malonetalk.model.holder.UserContextHolder;
import io.github.malonetalk.model.vo.ListVo;
import io.github.malonetalk.model.vo.SessionDebugMessageVo;
import io.github.malonetalk.service.session.SessionDebugService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 受调试权限保护的会话诊断接口，响应契约与 AgentScope 消息类型解耦。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/agent/session")
public class AgentDebugController {
    private final SessionDebugService debug;
    private final UserContextHolder users;
    private final SessionDebugConverter converter;

    @GetMapping("/{sessionId}/debug")
    @RequirePermission(PermissionEnum.ANALYSIS_SESSION_DEBUG)
    public ListVo<SessionDebugMessageVo> getSessionDebug(@PathVariable String sessionId) {
        return new ListVo<>(
                debug.messages(sessionId, users.checkAndGet()).stream()
                        .map(converter::toVo)
                        .toList());
    }
}
