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

import io.agentscope.core.memory.Memory;
import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;
import io.github.malonetalk.agent.tools.DataAgentTool;
import io.github.malonetalk.agent.tools.ToolExceptionMapper;
import io.github.malonetalk.agent.tools.ToolResultBoConverter;
import io.github.malonetalk.common.ToolCallConstants;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.ToolResultBo;
import io.github.malonetalk.service.asset.ReportContentService;
import io.github.malonetalk.service.asset.ReportService;
import io.github.malonetalk.service.metric.MetricClarificationService;
import io.github.malonetalk.service.permission.PermissionService;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@AllArgsConstructor
public class GenerateReportTool implements DataAgentTool {

    private final MetricClarificationService clarification;

    private final PermissionService permissions;

    private final ReportService reportService;
    private final ReportContentService reportContent;
    private final ToolExceptionMapper toolExceptionMapper;

    @Tool(
            name = ToolCallConstants.GENERATE_REPORT,
            converter = ToolResultBoConverter.class,
            description =
                    """
                    保存数据分析报告。
                    只有当前面所有分析步骤均成功完成时，才调用本工具保存报告。如果前面的分析尚未完成或出现错误，
                    请先解决分析过程中的问题，而非直接调用本工具。
                    报告正文需基于用户问题、SQL 查询结果和分析过程，生成结构化、逻辑清晰的 Markdown 文档。
                    图表必须使用 {{chart:图表Result ID}} 引用 generate_chart 已验证图表；
                    数据表和 Python 计算结果必须使用 {{result:Result ID}} 引用 execute_sql/execute_python 结果。
                    服务端注入完整真实数值和来源。禁止手写图表配置、数据表或计算结果，禁止使用截断数据。

                    返回值：工具返回 "SUCCESS: <报告ID>" 表示保存成功；失败时返回结构化工具错误。
                    当保存失败时，请尽可能重试（有限次），尝试恢复。如果失败原因无法通过有限次重试解决，
                    则将失败原因告知用户，并直接将完整的报告内容输出给用户。
                    当保存成功时，无需将报告内容复述给用户，直接告知用户"报告生成成功，请查看"即可。
                    """)
    public ToolResultBo generateReport(
            @ToolParam(
                            name = "title",
                            description =
                                    """
                                    报告标题，应简洁准确地概括本次分析的主题和核心结论
                                    """)
                    String title,
            @ToolParam(
                            name = "markdownText",
                            description =
                                    """
                                    完整的 Markdown 格式报告正文。
                                    必须使用 Markdown 语法，禁止 HTML 或内联脚本。
                                    标题与段落清晰分层，合理使用列表、表格和代码块，关注可读性与信息密度。
                                    至少包含一个真实结果引用，例如 {{chart:图表Result ID}} 或 {{result:查询或Python的Result ID}}。
                                    引用 ID 必须来自本会话成功执行的工具；图表仅可引用 generate_chart 返回的 Result ID。
                                    数据表和计算数值由服务端填充，不得重新抄写数据；禁止 echarts/json/data-agent-chart 图表代码块。
                                    报告建议包含：执行摘要 → 分析背景与用户诉求 → 分析过程 → 结果解读与洞察 → 建议与后续行动。
                                    所有结论必须基于实际数据结果推理，不得杜撰。
                                    """)
                    String markdownText,
            Memory memory,
            ToolCallContext ctx) {
        return toolExceptionMapper.runResult(
                () -> {
                    clarification.requireResolved(ctx);
                    permissions.require(ctx.userId(), PermissionEnum.ASSET_REPORT_GENERATE);
                    return ToolResultBo.of(
                            ToolCallConstants.SUCCESS_PREFIX
                                    + reportService.create(
                                            ctx.sessionId(),
                                            title,
                                            reportContent.resolve(
                                                    markdownText, memory.getMessages(), ctx)));
                });
    }
}
