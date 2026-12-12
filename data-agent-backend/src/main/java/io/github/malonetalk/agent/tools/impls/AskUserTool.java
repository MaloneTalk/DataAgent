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
package io.github.malonetalk.agent.tools.impls;

import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;
import io.agentscope.core.tool.ToolSuspendException;
import io.github.malonetalk.agent.tools.DataAgentTool;
import io.github.malonetalk.agent.tools.ToolResultBoConverter;
import io.github.malonetalk.common.ToolCallConstants;
import io.github.malonetalk.model.bo.ToolResultBo;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class AskUserTool implements DataAgentTool {

    @Tool(
            name = ToolCallConstants.ASK_USER,
            converter = ToolResultBoConverter.class,
            description =
                    """
                    当业务口径、数据范围、指标选择或操作意图不明确时，向用户提出具体问题并等待答复。
                    问题应列明需要确认的选项和差异，不能替用户猜测指标或扩大数据范围。
                    此工具会挂起当前执行，收到用户回复后续接；它不查询数据，也不代表分析已完成。
                    """)
    public ToolResultBo askUser(
            @ToolParam(name = "question", description = "需要用户确认的问题；给出必要背景、候选项和差异，避免重复询问已明确的信息。")
                    String question) {
        log.info("Agent asks user: {}", question);
        throw new ToolSuspendException(question);
    }
}
