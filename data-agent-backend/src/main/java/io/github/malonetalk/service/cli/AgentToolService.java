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
package io.github.malonetalk.service.cli;

import io.github.malonetalk.model.bo.AgentToolCallResultBo;
import io.github.malonetalk.model.bo.AgentToolDefinitionBo;
import io.github.malonetalk.model.bo.UserContextBo;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** 外部 Agent 工具调用能力，负责可信用户上下文和调用追踪。 */
public interface AgentToolService {
    /** 返回已注册且允许通过 REST 调用的工具定义。 */
    List<AgentToolDefinitionBo> listTools();

    /** 在用户当前可访问的数据源范围内执行工具，并返回本次调用的追踪信息。 */
    AgentToolCallResultBo callTool(
            String name,
            Map<String, Object> input,
            UserContextBo user,
            Optional<String> externalSessionId);

    /** 在指定 step-up token 下执行工具；显式传递证明以支持敏感工具的二次验证。 */
    default AgentToolCallResultBo callTool(
            String name,
            Map<String, Object> input,
            UserContextBo user,
            Optional<String> externalSessionId,
            String stepUpToken) {
        return callTool(name, input, user, externalSessionId);
    }
}
