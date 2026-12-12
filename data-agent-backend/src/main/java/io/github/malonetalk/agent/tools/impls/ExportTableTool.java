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

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.memory.Memory;
import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;
import io.github.malonetalk.agent.tools.DataAgentTool;
import io.github.malonetalk.agent.tools.ToolExceptionMapper;
import io.github.malonetalk.agent.tools.ToolResultBoConverter;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.model.bo.SqlToolMetadataBo;
import io.github.malonetalk.model.bo.TableExportCommandBo;
import io.github.malonetalk.model.bo.TableExportResponse;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.ToolResultBo;
import io.github.malonetalk.service.asset.QueryResultService;
import io.github.malonetalk.service.asset.TableExportService;
import io.github.malonetalk.service.metric.MetricClarificationService;
import io.github.malonetalk.service.permission.PermissionService;
import java.util.Map;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@AllArgsConstructor
public class ExportTableTool implements DataAgentTool {

    private final MetricClarificationService clarification;

    private final PermissionService permissions;

    private final QueryResultService queryResults;
    private final TableExportService tableExportService;
    private final ToolExceptionMapper toolExceptionMapper;
    private final ObjectMapper objectMapper;

    @Tool(
            name = "export_table",
            converter = ToolResultBoConverter.class,
            description =
                    """
                    根据本会话 preview_data 或 execute_python 返回的 result_id，直接将已有完整快照导出为 CSV 文件。
                    导出全部已保存行，不只导出聊天预览的前100行；最多10000行，截断或超出导出上限的快照会被拒绝。
                    此工具不接收 SQL 或 datasource_id，不重新查询数据库，也不执行数据计算；会重新验证会话归属及当前表列权限。
                    需要先计算时调用 execute_python(result_id)，再将其返回的新 Result ID 传给本工具。
                    若计算时就需要 XLSX 或 JSON，可使用 execute_python 的 output_format；已有结果直接下载 CSV 使用本工具。
                    CSV 附件保存在同一快照目录，返回原 Result ID 和下载链接，不新建导出 ID、不展开完整文件内容。
                    继续分析仍使用这个 Result ID；附件与快照同时到期，删除附件不删除快照数据。traceId 不是 Result ID。
                    """)
    public ToolResultBo exportTable(
            @ToolParam(
                            name = "result_id",
                            description =
                                    "本会话 preview_data 或 execute_python 返回的未截断 Result"
                                            + " ID；导出完整快照而非仅前100行。")
                    String resultId,
            @ToolParam(name = "title", description = "简洁准确的导出标题，说明数据范围或用途。") String title,
            Memory memory,
            ToolCallContext ctx) {
        return toolExceptionMapper.runResult(
                () -> {
                    clarification.requireResolved(ctx);
                    permissions.require(ctx.userId(), PermissionEnum.ASSET_EXPORT_CREATE);
                    var snapshot = queryResults.resolve(resultId, memory.getMessages(), ctx);
                    var result =
                            tableExportService.create(
                                    TableExportCommandBo.builder()
                                            .context(ctx)
                                            .snapshot(snapshot)
                                            .title(title)
                                            .build());
                    var export = result.export();
                    var source = snapshot.source();
                    var metadata =
                            SqlToolMetadataBo.builder()
                                    .datasourceId(source.datasourceId())
                                    .datasourceName(source.datasourceName())
                                    .databaseName(source.databaseName())
                                    .executedSql(result.executedSql())
                                    .authorizedColumns(result.authorizedColumns())
                                    .returnedRows(export.rowCount())
                                    .truncated(false)
                                    .build();
                    Map<String, Object> resultMetadata =
                            objectMapper.convertValue(
                                    metadata, new TypeReference<Map<String, Object>>() {});
                    resultMetadata.put("resultId", snapshot.resultId());
                    resultMetadata.put("rowCount", export.rowCount());
                    resultMetadata.put("sourceResultId", snapshot.resultId());
                    resultMetadata.put("downloadUrl", export.downloadUrl());
                    return new ToolResultBo(formatResult(export), resultMetadata);
                });
    }

    private String formatResult(TableExportResponse export) {
        return "Result ID: " + export.resultId() + "\nDownload URL: " + export.downloadUrl();
    }
}
