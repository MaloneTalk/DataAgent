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

import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.infrastructure.result.ResultExportFileStore;
import io.github.malonetalk.infrastructure.result.ResultSnapshotFileStore;
import io.github.malonetalk.model.bo.AccessScope;
import io.github.malonetalk.model.bo.QuerySnapshotBo;
import io.github.malonetalk.model.bo.ResultDownloadBo;
import io.github.malonetalk.model.bo.ResultExportAttachmentBo;
import io.github.malonetalk.model.bo.ResultSnapshotMetadataBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.converter.ResultSnapshotConverter;
import io.github.malonetalk.properties.ResultSnapshotProperties;
import io.github.malonetalk.service.asset.ResultAccessService;
import io.github.malonetalk.service.asset.ResultSnapshotService;
import io.github.malonetalk.service.permission.SessionOwnershipService;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/** 协调会话文件快照的发布、归属与附件操作；快照不按时间自动失效或清理。 */
@Service
@RequiredArgsConstructor
public class ResultSnapshotServiceImpl implements ResultSnapshotService {
    private final ResultSnapshotProperties properties;
    private final ResultSnapshotFileStore files;
    private final ResultSnapshotConverter converter;
    private final ResultExportFileStore exports;
    private final ResultAccessService access;
    private final SessionOwnershipService ownership;

    @Override
    public Map<String, Object> save(QuerySnapshotBo snapshot, ToolCallContext context) {
        return save(snapshot, context, Optional.empty());
    }

    @Override
    public Map<String, Object> save(
            QuerySnapshotBo snapshot, ToolCallContext context, Optional<Path> exportFile) {
        return publish(snapshot, context, exportFile, false);
    }

    @Override
    public Map<String, Object> saveWithCsv(QuerySnapshotBo snapshot, ToolCallContext context) {
        return publish(snapshot, context, Optional.empty(), true);
    }

    /** 元信息作为最后的发布标记；附件失败时不能留下看似成功的结果引用。 */
    private Map<String, Object> publish(
            QuerySnapshotBo snapshot,
            ToolCallContext context,
            Optional<Path> exportFile,
            boolean generateCsv) {
        requirePublishable(snapshot, context);
        requireActive(context);
        Path directory = files.directory(context.sessionId(), snapshot.resultId());
        boolean created = false;
        boolean published = false;
        try {
            files.createDirectory(directory);
            created = true;
            long bytes =
                    files.writeRows(directory, snapshot.result(), () -> requireActive(context));
            var metadata = converter.toMetadata(snapshot, context, bytes);
            if (generateCsv) {
                exports.writeInitialCsv(
                        context.sessionId(),
                        snapshot.resultId(),
                        snapshot.result(),
                        () -> requireActive(context));
                metadata = metadata.toBuilder().outputFormat("csv").build();
            } else if (exportFile.isPresent()) {
                metadata =
                        metadata.toBuilder()
                                .outputFormat(
                                        exports.copyExport(
                                                exportFile.get(),
                                                context.sessionId(),
                                                snapshot.resultId()))
                                .build();
            }
            requireActive(context);
            files.writeMetadata(metadata);
            published = true;
            return Map.of(
                    "resultId", snapshot.resultId(),
                    "storedExternally", true,
                    "returnedRows", snapshot.result().totalRows(),
                    "truncated", snapshot.result().truncated());
        } catch (IOException exception) {
            throw BusinessErrorBuilder.forType(ErrorType.OPERATION_FAILED)
                    .message("Failed to store analysis result.")
                    .cause(exception)
                    .toException();
        } finally {
            // 元信息最后发布；失败时只清理本次成功创建、尚未发布的目录。
            if (created && !published) files.removeFiles(directory);
        }
    }

    /** 使用文件元信息校验归属和当前权限，不为下载重新加载数据行。 */
    @Override
    public ResultDownloadBo resolveDownload(
            String sessionId, String resultId, Optional<String> format, UserContextBo user) {
        AccessScope scope =
                Boolean.TRUE.equals(user.superAdmin())
                        ? AccessScope.all()
                        : AccessScope.ownedBy(user.userId());
        var metadata = requireAccessible(sessionId, resultId, scope);
        ownership.requireOwnership(scope, sessionId);
        var context = access.context(sessionId, user);
        access.authorize(describe(metadata), context);
        String selectedFormat =
                format.filter(StringUtils::hasText)
                        .or(() -> Optional.ofNullable(metadata.outputFormat()))
                        .orElse("csv");
        return exports.openDownload(sessionId, resultId, selectedFormat);
    }

    @Override
    public QuerySnapshotBo loadRows(QuerySnapshotBo snapshot, ToolCallContext context) {
        var metadata =
                requireAccessible(
                        context.sessionId(),
                        snapshot.resultId(),
                        AccessScope.ownedBy(context.userId()));
        requireActive(context);
        var loaded =
                files.loadRows(
                        context.sessionId(), describe(metadata), () -> requireActive(context));
        requireActive(context);
        return loaded;
    }

    @Override
    public ResultExportAttachmentBo publishCsv(
            QuerySnapshotBo snapshot, String title, ToolCallContext context) {
        var metadata =
                requireAccessible(
                        context.sessionId(),
                        snapshot.resultId(),
                        AccessScope.ownedBy(context.userId()));
        ownership.requireOwnership(AccessScope.ownedBy(context.userId()), metadata.sessionId());
        requireActive(context);
        try {
            return exports.publishCsv(
                    context.sessionId(),
                    snapshot.resultId(),
                    snapshot.result(),
                    title,
                    () -> requireActive(context));
        } catch (IOException exception) {
            throw exportFailed(exception);
        }
    }

    @Override
    public List<ResultExportAttachmentBo> listAttachments(ResultSnapshotMetadataBo metadata) {
        return exports.listAttachments(metadata);
    }

    @Override
    public void deleteAttachment(
            String sessionId, String resultId, String format, AccessScope scope) {
        requireAccessible(sessionId, resultId, scope);
        ownership.requireOwnership(scope, sessionId);
        try {
            exports.deleteAttachment(sessionId, resultId, format);
        } catch (IOException exception) {
            throw exportFailed(exception);
        }
    }

    private BusinessException exportFailed(IOException exception) {
        return BusinessErrorBuilder.forType(ErrorType.OPERATION_FAILED)
                .message("Failed to update result export file.")
                .cause(exception)
                .toException();
    }

    private void requirePublishable(QuerySnapshotBo snapshot, ToolCallContext context) {
        var result = snapshot.result();
        if (result.rows().size() > properties.getMaxRows()
                || result.totalRows() != result.rows().size())
            throw BusinessErrorBuilder.forType(ErrorType.RESULT_LIMIT_EXCEEDED).toException();
        if (context.userId() == null
                || context.userId() <= 0
                || context.sessionId() == null
                || context.sessionId().isBlank())
            throw BusinessErrorBuilder.forType(ErrorType.FORBIDDEN).toException();
    }

    /** 转换文件和最终发布都遵守同一取消信号。 */
    private void requireActive(ToolCallContext context) {
        context.execution().ifPresent(execution -> execution.checkCancelled());
        if (Thread.currentThread().isInterrupted())
            throw BusinessErrorBuilder.forType(ErrorType.REQUEST_CANCELLED).toException();
    }

    @Override
    public Optional<QuerySnapshotBo> findMetadata(String resultId, ToolCallContext context) {
        requireActive(context);
        return readMetadata(context.sessionId(), resultId)
                .map(
                        metadata -> {
                            if (!metadata.userId().equals(context.userId())
                                    || !metadata.sessionId().equals(context.sessionId()))
                                throw BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                                        .toException();
                            requireActive(context);
                            return describe(metadata);
                        });
    }

    @Override
    public QuerySnapshotBo describe(ResultSnapshotMetadataBo metadata) {
        return converter.toSnapshot(metadata);
    }

    @Override
    public ResultSnapshotMetadataBo requireAccessible(
            String sessionId, String resultId, AccessScope scope) {
        return readMetadata(sessionId, resultId)
                .filter(value -> sessionId.equals(value.sessionId()))
                .filter(value -> scope.userId().map(value.userId()::equals).orElse(true))
                .orElseThrow(
                        () ->
                                BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                                        .toException());
    }

    @Override
    public List<ResultSnapshotMetadataBo> listAvailable(
            AccessScope scope, Optional<String> sessionId) {
        try {
            return files.listMetadata(sessionId).stream()
                    .filter(value -> scope.userId().map(value.userId()::equals).orElse(true))
                    .filter(value -> sessionId.map(value.sessionId()::equals).orElse(true))
                    .toList();
        } catch (IOException exception) {
            throw BusinessErrorBuilder.forType(ErrorType.OPERATION_FAILED)
                    .message("Failed to list analysis results.")
                    .cause(exception)
                    .toException();
        }
    }

    private Optional<ResultSnapshotMetadataBo> readMetadata(String sessionId, String resultId) {
        try {
            return files.readMetadata(sessionId, resultId);
        } catch (IOException exception) {
            throw BusinessErrorBuilder.forType(ErrorType.OPERATION_FAILED)
                    .message("Failed to read result metadata.")
                    .cause(exception)
                    .toException();
        }
    }
}
