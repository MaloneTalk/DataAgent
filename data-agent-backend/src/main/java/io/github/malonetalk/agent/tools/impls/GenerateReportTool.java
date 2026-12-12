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
                    保存基于已完成分析的数据报告；相关步骤失败、指标歧义未解决或关键结果缺失时，先处理原因再保存。
                    正文使用结构清晰的 Markdown，结论必须来自本会话成功执行且未截断的真实结果，明确筛选范围和统计口径。
                    图表使用 {{chart:图表Result ID}} 引用 generate_chart 已验证图表；数据表和计算结果使用 {{result:Result ID}} 引用 preview_data 或 execute_python 的结果。
                    服务端从快照填充真实数值与来源。禁止手写图表配置、完整数据表或计算结果，禁止使用截断结果或虚构ID。
                    preview_data 文本最多展示前100行，Result ID 引用完整的有界快照；文本省略不等于快照截断。
                    统计结论应来自 SQL 聚合或 execute_python 对完整未截断快照的计算，不能把前100行展示内容汇总冒充总体。
                    此工具不执行查询、不计算指标，只引用已保存的结果；报告表格最多200行，超限时应先聚合或筛选。
                    返回 SUCCESS: <报告ID> 表示保存成功；失败时按结构化错误的 hint 修正原因，不能盲目重复提交。
                    无法恢复时说明报告未保存及失败原因；保存成功后告知用户查看报告，无需复述全文。
                    """)
    public ToolResultBo generateReport(
            @ToolParam(name = "title", description = "报告标题，简洁准确地概括本次分析主题和有真实结果支持的结论。") String title,
            @ToolParam(
                            name = "markdownText",
                            description =
                                    """
                                    完整 Markdown 报告正文，禁止 HTML、内联脚本及 echarts/json/data-agent-chart 图表代码块。
                                    至少包含一个真实引用：{{chart:图表Result ID}} 或 {{result:查询或Python的Result ID}}。
                                    引用必须来自本会话成功执行的工具；图表ID来自 generate_chart，结果ID来自 preview_data 或 execute_python。
                                    数据表和计算数值由服务端读取快照填充，不重抄数据，不引用截断快照，不把完整数据写进工具参数或会话。
                                    清晰说明数据范围、口径与限制；结论只覆盖已有证据，不能把前100行展示内容当作完整快照或推断未查询到的总体。
                                    可按执行摘要、背景、分析过程、结果解读、建议组织正文。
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
