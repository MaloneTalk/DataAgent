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
import io.github.malonetalk.model.bo.SessionInfo;
import io.github.malonetalk.model.bo.TurnItem;
import io.github.malonetalk.model.dto.CreateSessionRequest;
import io.github.malonetalk.model.holder.UserContextHolder;
import io.github.malonetalk.model.vo.ListVo;
import io.github.malonetalk.model.vo.ScalarVo;
import io.github.malonetalk.service.permission.SessionOwnershipService;
import io.github.malonetalk.service.session.SessionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 会话资源入口，保留既有 URL 及创建、删除响应的标量 data 格式。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/agent")
public class AgentSessionController {
    private final SessionService sessions;
    private final SessionOwnershipService access;
    private final UserContextHolder users;

    @GetMapping("/session/{sessionId}/history")
    @RequirePermission(PermissionEnum.ANALYSIS_SESSION_READ)
    public ListVo<TurnItem> getSessionHistory(@PathVariable String sessionId) {
        return new ListVo<>(
                sessions.getSessionHistory(
                        sessionId, access.readScope(users.checkAndGet()), users.checkAndGet()));
    }

    @GetMapping("/sessions")
    @RequirePermission(PermissionEnum.ANALYSIS_SESSION_READ)
    public ListVo<SessionInfo> listSessions() {
        return new ListVo<>(sessions.listSessions(access.readScope(users.checkAndGet())));
    }

    @PostMapping("/session")
    @RequirePermission(PermissionEnum.ANALYSIS_CHAT_USE)
    public ScalarVo<String> createSession(@Valid @RequestBody CreateSessionRequest request) {
        return new ScalarVo<>(
                sessions.createAgentScopeSession(
                        users.checkAndGet().userId(), request.modelConfigId()));
    }

    @DeleteMapping("/session/{sessionId}")
    @RequirePermission(PermissionEnum.ANALYSIS_SESSION_DELETE)
    public ScalarVo<Boolean> clearSession(@PathVariable String sessionId) {
        sessions.clearSession(sessionId, users.requireAccessScope());
        return new ScalarVo<>(true);
    }

    @DeleteMapping("/session")
    @RequirePermission(PermissionEnum.ANALYSIS_SESSION_DELETE_ALL)
    public ScalarVo<Boolean> clearAllSessions() {
        sessions.clearAllSessions();
        return new ScalarVo<>(true);
    }
}
