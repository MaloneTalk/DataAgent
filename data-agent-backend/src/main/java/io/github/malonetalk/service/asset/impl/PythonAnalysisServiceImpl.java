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
package io.github.malonetalk.service.asset.impl;

import io.agentscope.core.message.Msg;
import io.github.malonetalk.annotation.RequirePermission;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.infrastructure.python.PythonProcessRunner;
import io.github.malonetalk.model.bo.PythonExecutionResultBo;
import io.github.malonetalk.model.bo.QuerySnapshotBo;
import io.github.malonetalk.model.bo.ResultExportFormat;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.ToolResultBo;
import io.github.malonetalk.model.converter.ResultPreviewConverter;
import io.github.malonetalk.service.asset.PythonAnalysisService;
import io.github.malonetalk.service.asset.QueryResultService;
import io.github.malonetalk.service.asset.ResultSnapshotService;
import io.github.malonetalk.service.metric.MetricClarificationService;
import io.github.malonetalk.service.permission.PermissionService;
import io.github.malonetalk.utils.ResultDownloadUrlUtils;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** 协调 Python 分析的授权、可信结果加载、进程执行与快照发布。 */
@Service
@RequiredArgsConstructor
public class PythonAnalysisServiceImpl implements PythonAnalysisService {
    private final MetricClarificationService clarification;
    private final PermissionService permissions;
    private final QueryResultService queryResults;
    private final ResultSnapshotService snapshots;
    private final ResultPreviewConverter preview;
    private final PythonProcessRunner python;

    /** 重新授权当前会话的完整快照，执行计算并发布结果；条件导出权限在实际需要文件时校验。 */
    @Override
    @RequirePermission(value = PermissionEnum.ANALYSIS_PYTHON_EXECUTE, userId = "#context.userId()")
    public ToolResultBo analyze(
            String resultId,
            String code,
            Optional<String> outputFormat,
            List<Msg> messages,
            ToolCallContext context) {
        clarification.requireResolved(context);
        Optional<String> format = authorizeExportFormat(outputFormat, context);
        var started = python.tryStart();
        if (started.isEmpty())
            throw failure(
                    ErrorCode.PYTHON_CAPACITY_EXCEEDED, "Too many concurrent Python executions.");
        try (var execution = started.orElseThrow()) {
            QuerySnapshotBo source = queryResults.resolve(resultId, messages, context);
            PythonExecutionResultBo result = execution.run(code, source.result(), format);
            result.failureCode()
                    .ifPresent(
                            errorCode -> {
                                throw failure(errorCode, result.output());
                            });
            return saveResult(code, source, result, format, context);
        }
    }

    private Optional<String> authorizeExportFormat(
            Optional<String> outputFormat, ToolCallContext context) {
        Optional<String> format =
                outputFormat
                        .map(String::trim)
                        .filter(value -> !value.isEmpty())
                        .map(value -> value.toLowerCase(Locale.ROOT));
        if (format.isPresent()) {
            if (!ResultExportFormat.SUPPORTED.contains(format.orElseThrow()))
                throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                        .message("output_format must be csv, xlsx or json.")
                        .toException();
            permissions.require(context.userId(), PermissionEnum.ASSET_EXPORT_CREATE);
        }
        return format;
    }

    /** 保留进程失败类型和诊断输出，由调用入口统一转换成 HTTP 或工具错误协议。 */
    private BusinessException failure(ErrorCode errorCode, String output) {
        ErrorType type =
                switch (errorCode) {
                    case REQUEST_TIMEOUT -> ErrorType.PYTHON_TIMEOUT;
                    case REQUEST_CANCELLED -> ErrorType.PYTHON_CANCELLED;
                    case PYTHON_CAPACITY_EXCEEDED -> ErrorType.PYTHON_BUSY;
                    case PAYLOAD_TOO_LARGE -> ErrorType.PYTHON_RESULT_LIMIT;
                    case PYTHON_EXECUTION_FAILED -> ErrorType.PYTHON_ANALYSIS_FAILED;
                    default -> ErrorType.defaultFor(errorCode);
                };
        return BusinessErrorBuilder.forType(type).message(output).toException();
    }

    /** 沿用源结果的授权信息，保存到当前会话，发布完成后才允许执行作用域清理导出临时文件。 */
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
        Optional<String> completeDisplay = preview.formatComplete(derived.result());
        boolean automaticExport = completeDisplay.isEmpty() && format.isEmpty();
        if (automaticExport)
            permissions.require(context.userId(), PermissionEnum.ASSET_EXPORT_CREATE);
        var reference =
                automaticExport
                        ? snapshots.saveWithCsv(derived, context)
                        : snapshots.save(derived, context, result.exportFile());
        Optional<String> fileFormat = automaticExport ? Optional.of("csv") : format;
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("success", true);
        metadata.put(QuerySnapshotBo.METADATA_KEY, reference);
        metadata.put("displayedCompletely", completeDisplay.isPresent());
        String text =
                "Result ID: "
                        + derived.resultId()
                        + "\n"
                        + completeDisplay.orElseGet(
                                () ->
                                        "计算完成，共 "
                                                + derived.result().totalRows()
                                                + " 行。结果超出聊天展示范围，完整结果已保存为文件，请下载查看。");
        if (fileFormat.isPresent()) {
            String url =
                    ResultDownloadUrlUtils.resultDownload(
                            context.sessionId(), derived.resultId(), fileFormat.orElseThrow());
            metadata.put("downloadUrl", url);
            metadata.put("outputFormat", fileFormat.orElseThrow());
            text += "\nDownload URL: " + url;
        }
        return new ToolResultBo(text, metadata);
    }
}
