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
package io.github.malonetalk.service.tool.impl;

import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.service.tool.ToolRiskService;
import io.github.malonetalk.spi.cli.ToolRiskPort;
import java.util.Map;
import org.springframework.stereotype.Service;

/** Shared risk-check entry point for AgentScope and REST/CLI tool calls. */
@Service
public class ToolRiskServiceImpl implements ToolRiskService, ToolRiskPort {

    /**
     * Currently allows every call. Add rules here, throwing {@link BusinessException} with the
     * rejection reason and a separate hint via {@code BusinessErrorBuilder.forType(...).message(...).hint(...).toException()}.
     * Identity and scope must come from {@code context}.
     */
    @Override
    public void requireAllowed(
            ToolCallContext context, String toolName, Map<String, Object> input) {
        // Concrete risk rules are intentionally deferred.
    }
}
