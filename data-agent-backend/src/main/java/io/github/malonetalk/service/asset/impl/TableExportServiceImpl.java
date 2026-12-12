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
package io.github.malonetalk.service.asset.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.malonetalk.entity.TableExport;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.infrastructure.result.ResultExportFileStore;
import io.github.malonetalk.mapper.TableExportMapper;
import io.github.malonetalk.model.bo.AccessScope;
import io.github.malonetalk.model.bo.PageResponse;
import io.github.malonetalk.model.bo.QueryResult;
import io.github.malonetalk.model.bo.ResultSnapshotMetadataBo;
import io.github.malonetalk.model.bo.TableExportCommandBo;
import io.github.malonetalk.model.bo.TableExportResource;
import io.github.malonetalk.model.bo.TableExportResponse;
import io.github.malonetalk.model.bo.TableExportResultBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.converter.TableExportConverter;
import io.github.malonetalk.model.dto.TableExportPageQuery;
import io.github.malonetalk.service.asset.ResultSnapshotService;
import io.github.malonetalk.service.asset.TableExportService;
import io.github.malonetalk.service.session.SessionOwnershipService;
import io.github.malonetalk.utils.RequestAssertUtils;
import io.github.malonetalk.utils.SemanticUtils;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** 以 resultId 管理快照附件；历史数据库导出仅保留列表与下载，不再写入或删除。 */
@Service
@RequiredArgsConstructor
public class TableExportServiceImpl implements TableExportService {
    private static final int MAX_TITLE_LENGTH = 255;
    private static final int MAX_EXPORT_ROWS = 10_000;
    private final TableExportMapper legacyExports;
    private final SessionOwnershipService ownership;
    private final ResultSnapshotService snapshots;
    private final ResultExportFileStore files;
    private final TableExportConverter converter;

    @Override
    public TableExportResultBo create(TableExportCommandBo command) {
        var context = command.context();
        var snapshot = command.snapshot();
        var source = snapshot.source();
        RequestAssertUtils.requireNonNull(source, "Result source cannot be missing.");
        ownership.requireOwnership(AccessScope.ownedBy(context.userId()), context.sessionId());
        var metadata =
                snapshots.requireAccessible(
                        snapshot.resultId(), AccessScope.ownedBy(context.userId()));
        if (!Objects.equals(metadata.sessionId(), context.sessionId()))
            throw exportNotFound(snapshot.resultId());
        requireExportable(snapshot.result());
        try {
            var attachment =
                    files.publishCsv(
                            snapshot.resultId(),
                            snapshot.result(),
                            exportTitle(command.title()),
                            () -> checkCancelled(context, metadata));
            return new TableExportResultBo(
                    converter.fromSnapshot(metadata, attachment),
                    source.executedSql(),
                    source.authorizedColumns());
        } catch (IOException exception) {
            throw writeFailed(exception);
        }
    }

    /** 不能把只有元数据或被截断的结果当作完整文件发布。 */
    private void requireExportable(QueryResult result) {
        if (result.truncated() || result.totalRows() != result.rows().size())
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message(
                            "Export requires a complete, untruncated result. Aggregate or filter"
                                    + " the source query first.")
                    .toException();
        if (result.rows().size() > MAX_EXPORT_ROWS)
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message(
                            "Export result exceeds "
                                    + MAX_EXPORT_ROWS
                                    + " rows. Filter or aggregate the result before exporting.")
                    .toException();
    }

    private String exportTitle(String title) {
        String resolved = title == null || title.isBlank() ? "table-export" : title.trim();
        return resolved.length() > MAX_TITLE_LENGTH
                ? resolved.substring(0, MAX_TITLE_LENGTH)
                : resolved;
    }

    /** 文件转换沿用聊天取消信号；执行中到期的快照也不能发布新附件。 */
    private void checkCancelled(ToolCallContext context, ResultSnapshotMetadataBo metadata) {
        context.execution().ifPresent(execution -> execution.checkCancelled());
        if (Thread.currentThread().isInterrupted())
            throw BusinessErrorBuilder.forType(ErrorType.REQUEST_CANCELLED).toException();
        if (!metadata.expiresAt().isAfter(LocalDateTime.now()))
            throw BusinessErrorBuilder.forType(ErrorType.RESULT_UNAVAILABLE).toException();
    }

    @Override
    public PageResponse<TableExportResponse> getExportPage(
            TableExportPageQuery query, AccessScope scope) {
        String sessionId = SemanticUtils.trimToNull(query.sessionId());
        if (sessionId != null) ownership.requireOwnership(scope, sessionId);
        int page = PageResponse.resolvePage(query.page());
        int size = PageResponse.resolvePageSize(query.pageSize());
        if (Boolean.TRUE.equals(query.legacy())) return legacyPage(sessionId, scope, page, size);
        List<TableExportResponse> attachments =
                snapshots.listAvailable().stream()
                        .filter(
                                metadata ->
                                        scope.userId()
                                                .map(id -> id.equals(metadata.userId()))
                                                .orElse(true))
                        .filter(
                                metadata ->
                                        sessionId == null || sessionId.equals(metadata.sessionId()))
                        .flatMap(
                                metadata ->
                                        files.listAttachments(metadata).stream()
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
        return PageResponse.of(items, attachments.size(), page, size);
    }

    private PageResponse<TableExportResponse> legacyPage(
            String sessionId, AccessScope scope, int page, int size) {
        IPage<TableExport> records =
                legacyExports.selectPage(
                        new Page<>(page, size), sessionId, scope.userId().orElse(null));
        return PageResponse.of(
                records.getRecords().stream().map(converter::fromLegacy).toList(),
                records.getTotal(),
                page,
                size);
    }

    @Override
    public TableExportResource findDownload(String id, AccessScope scope) {
        RequestAssertUtils.requireNotBlank(id, "id cannot be blank.");
        TableExport record = legacyExports.selectById(id);
        if (record == null) throw exportNotFound(id);
        ownership.requireOwnership(scope, record.getSessionId());
        // 先授权轻量记录，再加载历史 BLOB，避免越权请求触发大字段读取。
        TableExport content = legacyExports.selectDownloadById(id);
        if (content == null || content.getCsvContent() == null) throw exportNotFound(id);
        return new TableExportResource(id + ".csv", content.getCsvContent());
    }

    @Override
    public void deleteAttachment(String resultId, String format, AccessScope scope) {
        var metadata = snapshots.requireAccessible(resultId, scope);
        ownership.requireOwnership(scope, metadata.sessionId());
        try {
            files.deleteAttachment(resultId, format);
        } catch (IOException exception) {
            throw writeFailed(exception);
        }
    }

    private BusinessException writeFailed(IOException exception) {
        return BusinessErrorBuilder.forType(ErrorType.OPERATION_FAILED)
                .message("Failed to update result export file.")
                .cause(exception)
                .toException();
    }

    private BusinessException exportNotFound(String id) {
        return BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                .message("Table export does not exist: id=" + id)
                .toException();
    }
}
