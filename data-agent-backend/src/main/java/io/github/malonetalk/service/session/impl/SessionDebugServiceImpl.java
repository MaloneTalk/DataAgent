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
package io.github.malonetalk.service.session.impl;

import io.github.malonetalk.model.bo.SessionDebugMessageBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.converter.SessionDebugConverter;
import io.github.malonetalk.service.permission.SessionOwnershipService;
import io.github.malonetalk.service.session.SessionDebugService;
import io.github.malonetalk.service.session.SessionService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Owns debug visibility and SDK message adaptation. */
@Service
@RequiredArgsConstructor
public class SessionDebugServiceImpl implements SessionDebugService {
    private final SessionService sessions;

    /** 调试与历史采用相同会话读取范围，证据查询不复用该策略。 */
    private final SessionOwnershipService access;

    private final SessionDebugConverter converter;

    @Override
    public List<SessionDebugMessageBo> messages(String sessionId, UserContextBo user) {
        return sessions.getSessionDebug(sessionId, access.readScope(user)).stream()
                .map(converter::toBo)
                .toList();
    }
}
