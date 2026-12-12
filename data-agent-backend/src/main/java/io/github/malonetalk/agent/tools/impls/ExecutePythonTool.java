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
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.infrastructure.python.PythonProcessRunner;
import io.github.malonetalk.model.bo.PythonExecutionResultBo;
import io.github.malonetalk.model.bo.QuerySnapshotBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.ToolResultBo;
import io.github.malonetalk.model.converter.ResultPreviewConverter;
import io.github.malonetalk.service.asset.QueryResultService;
import io.github.malonetalk.service.asset.ResultSnapshotService;
import io.github.malonetalk.service.metric.MetricClarificationService;
import io.github.malonetalk.service.permission.PermissionService;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Python 工具入口只编排授权、可信输入解析和结果发布，进程资源由执行作用域管理。 */
@RequiredArgsConstructor
@Component
public class ExecutePythonTool implements DataAgentTool {
    private static final Set<String> OUTPUT_FORMATS = Set.of("csv", "xlsx", "json");
    private final MetricClarificationService clarification;
    private final PermissionService permissions;
    private final ToolExceptionMapper toolExceptionMapper;
    private final QueryResultService queryResults;
    private final ResultSnapshotService snapshots;
    private final ResultPreviewConverter preview;
    private final PythonProcessRunner python;

    @Tool(
            name = "execute_python",
            converter = ToolResultBoConverter.class,
            description =
                    """
                    Execute Python code for data analysis. \
                    Available libraries: pandas, numpy, scipy. \
                    Provide a result_id from execute_sql or execute_python in this conversation. \
                    The server injects its complete rows as data (list of dicts) and column names as columns. \
                    Use those variables instead of copying or inventing input data. \
                    Assign computed rows to result, a JSON-compatible list of dicts with identical string keys \
                    and scalar values. For pandas use df.to_dict(orient='records'). \
                    The SQL preview is not the complete input: data includes all stored rows. \
                    Fractional input values are decimal.Decimal for exact decimal arithmetic; \
                    explicitly convert numeric columns to float for approximate statistics when needed. \
                    Use this for larger data processing, comparisons, statistics and analysis. \
                    Assign result to computed rows; the server saves them under a new Result ID and returns only a preview. \
                    Optionally set output_format to csv, xlsx or json to export result as a downloadable file. \
                    Do not write export files yourself. Prints are supplementary and limited.\
                    """)
    public ToolResultBo executePython(
            @ToolParam(
                            name = "result_id",
                            description = "Result ID returned by execute_sql or execute_python")
                    String resultId,
            @ToolParam(
                            name = "code",
                            description =
                                    """
                                    Python code to execute for data analysis. \
                                    Read injected data/columns and assign JSON-compatible rows to result.\
                                    """)
                    String code,
            @ToolParam(
                            name = "output_format",
                            description =
                                    "Optional export format for the computed result: csv, xlsx or"
                                            + " json",
                            required = false)
                    String outputFormat,
            Memory memory,
            ToolCallContext ctx) {
        return toolExceptionMapper.runResult(
                () -> executeAuthorized(resultId, code, outputFormat, memory, ctx));
    }

    private ToolResultBo executeAuthorized(
            String resultId,
            String code,
            String outputFormat,
            Memory memory,
            ToolCallContext context) {
        clarification.requireResolved(context);
        permissions.require(context.userId(), PermissionEnum.ANALYSIS_PYTHON_EXECUTE);
        Optional<String> format = authorizeExportFormat(outputFormat, context);
        var started = python.tryStart();
        if (started.isEmpty())
            return failure(
                    ErrorCode.PYTHON_CAPACITY_EXCEEDED, "Too many concurrent Python executions.");
        try (var execution = started.orElseThrow()) {
            QuerySnapshotBo source = queryResults.resolve(resultId, memory.getMessages(), context);
            PythonExecutionResultBo result = execution.run(code, source.result(), format);
            return result.failureCode()
                    .map(errorCode -> failure(errorCode, result.output()))
                    .orElseGet(() -> saveResult(code, source, result, format, context));
        }
    }

    private Optional<String> authorizeExportFormat(String outputFormat, ToolCallContext context) {
        Optional<String> format =
                Optional.ofNullable(outputFormat)
                        .map(String::trim)
                        .filter(value -> !value.isEmpty())
                        .map(value -> value.toLowerCase(Locale.ROOT));
        if (format.isPresent()) {
            if (!OUTPUT_FORMATS.contains(format.orElseThrow()))
                throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                        .message("output_format must be csv, xlsx or json.")
                        .toException();
            permissions.require(context.userId(), PermissionEnum.ASSET_EXPORT_CREATE);
        }
        return format;
    }

    /** 根据进程提供的失败类型给出恢复步骤；诊断输出随统一错误协议保留，供 Agent 修正代码。 */
    private ToolResultBo failure(ErrorCode errorCode, String output) {
        ErrorType type =
                switch (errorCode) {
                    case REQUEST_TIMEOUT -> ErrorType.PYTHON_TIMEOUT;
                    case REQUEST_CANCELLED -> ErrorType.PYTHON_CANCELLED;
                    case PYTHON_CAPACITY_EXCEEDED -> ErrorType.PYTHON_BUSY;
                    case PAYLOAD_TOO_LARGE -> ErrorType.PYTHON_RESULT_LIMIT;
                    case PYTHON_EXECUTION_FAILED -> ErrorType.PYTHON_ANALYSIS_FAILED;
                    default -> ErrorType.defaultFor(errorCode);
                };
        return toolExceptionMapper.failure(
                BusinessErrorBuilder.forType(type).message(output).build());
    }

    /** 沿用源结果的授权快照和过期时间，发布完成后才允许执行作用域清理导出文件。 */
    private ToolResultBo saveResult(
            String code,
            QuerySnapshotBo source,
            PythonExecutionResultBo result,
            Optional<String> format,
            ToolCallContext context) {
        QuerySnapshotBo derived =
                source.toBuilder()
                        .resultId(UUID.randomUUID().toString())
                        .result(result.result().orElseThrow())
                        .sourceResultId(source.resultId())
                        .code(code)
                        .build();
        var reference = snapshots.save(derived, context, result.exportFile());
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("success", true);
        metadata.put(QuerySnapshotBo.METADATA_KEY, reference);
        String text = "Result ID: " + derived.resultId() + "\n" + preview.format(derived.result());
        if (format.isPresent()) {
            String url = "/api/results/" + derived.resultId() + "/download";
            metadata.put("downloadUrl", url);
            metadata.put("outputFormat", format.orElseThrow());
            text += "\nDownload URL: " + url;
        }
        return new ToolResultBo(text + "\n" + result.output(), metadata);
    }
}
