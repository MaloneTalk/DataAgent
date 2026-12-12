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
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.ToolResultBo;
import io.github.malonetalk.service.asset.PythonAnalysisService;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 将 Agent 参数和记忆适配到 Python 分析服务，并在工具边界转换业务错误。 */
@RequiredArgsConstructor
@Component
public class ExecutePythonTool implements DataAgentTool {
    private final PythonAnalysisService analysis;
    private final ToolExceptionMapper toolExceptionMapper;

    @Tool(
            name = "execute_python",
            converter = ToolResultBoConverter.class,
            description =
                    """
                    对本会话已有且未截断的 result_id 执行 Python 计算，支持 pandas、numpy、scipy。
                    输入只能来自 preview_data 或 execute_python 成功返回的 result_id。服务端注入 data（字典行列表）和 columns（列名）。
                    preview_data 文本最多展示前100行，data 包含快照保存的所有行；查询快照行数上限由 analysis-results.max-rows 配置，默认10000行。
                    文本省略不等于快照截断；truncated=true 的快照不能分析，应先调整查询范围或聚合粒度。
                    本工具不能额外查询数据库或补齐未保存的数据，禁止重抄或编造输入数据。
                    对完整快照进行比较、统计和分析，结论须遵守原 SQL 的过滤、LIMIT 或采样范围；不能汇总前100行展示内容冒充总体。
                    将计算结果赋给 result：各行字符串键一致、值为 JSON 可序列化标量的字典列表；DataFrame 可用 df.to_dict(orient='records')。
                    小数输入使用 decimal.Decimal 保留精度；确需近似统计时显式转为 float。
                    服务端保存完整计算结果并返回新的 Result ID；结果不超过100行且完整文本不超过16000字符时，完整展示所有行与单元格。
                    超过任一展示限制时不返回局部结果，自动导出完整文件，只返回行数、Result ID 和下载链接；自动导出需要导出权限。
                    output_format 可选 csv、xlsx、json；未指定但需要文件时自动生成 CSV，显式指定时使用所选格式。
                    会话只保存范围内的完整展示或摘要及链接；完整结果与元信息保存在快照文件中。
                    不要自行写导出文件，也不要打印完整输入或结果；stdout/stderr 不回传会话，失败仅返回错误类型和位置等诊断。
                    """)
    public ToolResultBo executePython(
            @ToolParam(
                            name = "result_id",
                            description =
                                    "本会话 preview_data 或 execute_python 返回的未截断 Result"
                                            + " ID；export_table 复用该 ID，不生成新结果。")
                    String resultId,
            @ToolParam(
                            name = "code",
                            description =
                                    "读取完整快照 data、columns 并将计算行赋给 result 的 Python"
                                            + " 代码；不得查库、补齐快照未保存的数据或编造输入。")
                    String code,
            @ToolParam(
                            name = "output_format",
                            description =
                                    "可选格式 csv、xlsx 或 json；超出100行或16000字符的完整展示范围且未指定格式时自动导出 CSV。",
                            required = false)
                    String outputFormat,
            Memory memory,
            ToolCallContext ctx) {
        return toolExceptionMapper.runResult(
                () ->
                        analysis.analyze(
                                resultId,
                                code,
                                Optional.ofNullable(outputFormat),
                                memory.getMessages(),
                                ctx));
    }
}
