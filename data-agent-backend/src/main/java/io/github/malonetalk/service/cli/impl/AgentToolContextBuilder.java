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
package io.github.malonetalk.service.cli.impl;

import io.github.malonetalk.helper.session.SessionIdHelper;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.service.permission.DataPermissionService;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 为外部 REST/PAT 调用建立统一会话上下文，保持工具调用与结果导出的会话隔离规则一致。 */
@Component
@RequiredArgsConstructor
public class AgentToolContextBuilder {
    private static final String CLIENT_AGENT_CODE = "CLIENT";
    private static final String DEFAULT_SESSION = "__default__";

    private final DataPermissionService dataPermissions;

    /** 将外部 session 归入 CLIENT 命名空间，并重新读取当前允许使用的数据源。 */
    public ToolCallContext build(UserContextBo user, Optional<String> externalSessionId) {
        return build(user, externalSessionId, null);
    }

    /** 为外部工具调用附加快照式 step-up token；未提供时保持普通调用行为。 */
    public ToolCallContext build(
            UserContextBo user, Optional<String> externalSessionId, String stepUpToken) {
        String sessionId =
                SessionIdHelper.buildSessionId(
                        CLIENT_AGENT_CODE,
                        user.userId(),
                        externalSessionId.map(String::trim).orElse(DEFAULT_SESSION));
        return ToolCallContext.builder()
                .sessionId(sessionId)
                .userId(user.userId())
                .datasourceIds(
                        dataPermissions.accessibleDatasourceIds(user).stream().sorted().toList())
                .stepUpToken(Optional.ofNullable(stepUpToken))
                .build();
    }
}
