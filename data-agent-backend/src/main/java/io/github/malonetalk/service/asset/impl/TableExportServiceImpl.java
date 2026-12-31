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

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.infrastructure.result.ResultExportFileStore;
import io.github.malonetalk.mapper.TableExportMapper;
import io.github.malonetalk.model.bo.AccessScope;
import io.github.malonetalk.model.bo.QueryResult;
import io.github.malonetalk.model.bo.TableExportCommandBo;
import io.github.malonetalk.model.bo.TableExportResource;
import io.github.malonetalk.model.bo.TableExportResponse;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.converter.TableExportConverter;
import io.github.malonetalk.model.dto.TableExportPageQuery;
import io.github.malonetalk.model.po.TableExport;
import io.github.malonetalk.properties.ResultSnapshotProperties;
import io.github.malonetalk.service.asset.QueryResultService;
import io.github.malonetalk.service.asset.ResultSnapshotService;
import io.github.malonetalk.service.asset.TableExportService;
import io.github.malonetalk.service.permission.SessionOwnershipService;
import io.github.malonetalk.utils.PageQueryUtils;
import io.github.malonetalk.utils.RequestAssertUtils;
import io.github.malonetalk.utils.SemanticUtils;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** 按会话与 resultId 管理快照附件；历史数据库导出仅保留列表与下载，不再写入或删除。 */
@Service
@RequiredArgsConstructor
public class TableExportServiceImpl implements TableExportService {
    private static final int MAX_TITLE_LENGTH = 255;
    private final TableExportMapper legacyExports;
    private final SessionOwnershipService ownership;
    private final ResultSnapshotService snapshots;
    private final ResultSnapshotProperties properties;
    private final TableExportConverter converter;
    private final QueryResultService queryResults;
    private final ResultExportFileStore exportFiles;

    @Override
    public TableExportResponse create(TableExportCommandBo command) {
        var context = command.context();
        var snapshot = command.snapshot();
        var source = snapshot.source();
        RequestAssertUtils.requireNonNull(source, "Result source cannot be missing.");
        requireExportable(snapshot.result());
        var attachment = snapshots.publishCsv(snapshot, exportTitle(command.title()), context);
        return converter.fromSnapshot(snapshot, context.sessionId(), attachment);
    }

    @Override
    public int streamCsv(ToolCallContext context, String resultId, OutputStream output) {
        // 外部会话没有聊天消息；只允许读取已发布到快照文件的结果，不重跑来源 SQL。
        var snapshot = queryResults.resolve(resultId, List.of(), context);
        requireExportable(snapshot.result());
        try {
            exportFiles.writeCsv(output, snapshot.result(), () -> {});
        } catch (IOException exception) {
            // 响应流被客户端中断按取消处理，最终由异常出口记录一次。
            throw BusinessErrorBuilder.forType(ErrorType.REQUEST_CANCELLED)
                    .message("Export stream was interrupted by the client.")
                    .cause(exception)
                    .toException();
        }
        return snapshot.result().rows().size();
    }

    /** 不能把只有元数据或被截断的结果当作完整文件发布。 */
    private void requireExportable(QueryResult result) {
        if (result.truncated() || result.totalRows() != result.rows().size())
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message(
                            "Export requires a complete, untruncated result. Aggregate or filter"
                                    + " the source query first.")
                    .toException();
        if (result.rows().size() > properties.getMaxRows())
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message(
                            "Export result exceeds "
                                    + properties.getMaxRows()
                                    + " rows. Filter or aggregate the result before exporting.")
                    .toException();
    }

    private String exportTitle(String title) {
        String resolved = title == null || title.isBlank() ? "table-export" : title.trim();
        return resolved.length() > MAX_TITLE_LENGTH
                ? resolved.substring(0, MAX_TITLE_LENGTH)
                : resolved;
    }

    @Override
    public IPage<TableExportResponse> getExportPage(TableExportPageQuery query, AccessScope scope) {
        String sessionId = SemanticUtils.trimToNull(query.sessionId());
        if (sessionId != null) ownership.requireOwnership(scope, sessionId);
        int page = PageQueryUtils.resolvePage(query.page());
        int size = PageQueryUtils.resolvePageSize(query.pageSize());
        if (Boolean.TRUE.equals(query.legacy())) return legacyPage(sessionId, scope, page, size);
        List<TableExportResponse> attachments =
                snapshots.listAvailable(scope, Optional.ofNullable(sessionId)).stream()
                        .flatMap(
                                metadata ->
                                        snapshots.listAttachments(metadata).stream()
                                                .map(
                                                        attachment ->
                                                                converter.fromSnapshot(
                                                                        metadata, attachment)))
                        .sorted(
                                Comparator.comparing(TableExportResponse::createTime)
                                        .reversed()
                                        .thenComparing(TableExportResponse::id)
                                        .thenComparing(TableExportResponse::format))
                        .toList();
        List<TableExportResponse> items =
                attachments.stream().skip((long) (page - 1) * size).limit(size).toList();
        return new Page<TableExportResponse>(page, size, attachments.size()).setRecords(items);
    }

    private IPage<TableExportResponse> legacyPage(
            String sessionId, AccessScope scope, int page, int size) {
        IPage<TableExport> records =
                legacyExports.selectPage(
                        new Page<>(page, size), sessionId, scope.userId().orElse(null));
        return records.convert(converter::fromLegacy);
    }

    @Override
    public TableExportResource findDownload(String sessionId, String id, AccessScope scope) {
        RequestAssertUtils.requireNotBlank(sessionId, "sessionId cannot be blank.");
        RequestAssertUtils.requireNotBlank(id, "id cannot be blank.");
        // 旧库 CSV 没有可重验的来源快照，仅允许超级管理员按全量审计范围下载。
        if (scope.userId().isPresent())
            throw BusinessErrorBuilder.forType(ErrorType.LEGACY_EXPORT_DOWNLOAD_FORBIDDEN)
                    .toException();
        TableExport record = legacyExports.selectById(id);
        if (record == null || !Objects.equals(record.getSessionId(), sessionId))
            throw exportNotFound(id);
        ownership.requireOwnership(scope, sessionId);
        // 先授权轻量记录，再加载历史 BLOB，避免越权请求触发大字段读取。
        TableExport content = legacyExports.selectDownloadById(id);
        if (content == null || content.getCsvContent() == null) throw exportNotFound(id);
        return new TableExportResource(id + ".csv", content.getCsvContent());
    }

    @Override
    public void deleteAttachment(
            String sessionId, String resultId, String format, AccessScope scope) {
        snapshots.deleteAttachment(sessionId, resultId, format, scope);
    }

    private BusinessException exportNotFound(String id) {
        return BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                .message("Table export does not exist: id=" + id)
                .toException();
    }
}
