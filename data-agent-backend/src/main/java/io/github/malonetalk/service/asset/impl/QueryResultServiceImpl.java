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

import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.ToolResultBlock;
import io.github.malonetalk.common.ToolCallConstants;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.infrastructure.result.ResultExportFileStore;
import io.github.malonetalk.infrastructure.result.ResultSnapshotFileStore;
import io.github.malonetalk.infrastructure.sql.SqlExecutor;
import io.github.malonetalk.model.bo.AccessScope;
import io.github.malonetalk.model.bo.ChartPayloadBo;
import io.github.malonetalk.model.bo.QuerySnapshotBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.converter.ResultSnapshotConverter;
import io.github.malonetalk.service.asset.QueryResultService;
import io.github.malonetalk.service.asset.ResultSnapshotService;
import io.github.malonetalk.service.permission.DataPermissionService;
import io.github.malonetalk.service.permission.PermissionService;
import io.github.malonetalk.service.session.SessionOwnershipService;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/** Resolves the existing conversation snapshots for Python, charts and reports. */
@Service
@RequiredArgsConstructor
public class QueryResultServiceImpl implements QueryResultService {
    private final PermissionService permissions;
    private final DataPermissionService dataPermissions;
    private final SqlExecutor sqlExecutor;
    private final ResultSnapshotConverter converter;
    private final ResultSnapshotService snapshots;
    private final ResultSnapshotFileStore files;
    private final ResultExportFileStore exports;
    private final SessionOwnershipService ownership;

    @Override
    public QuerySnapshotBo resolve(String resultId, List<Msg> messages, ToolCallContext context) {
        return resolve(resultId, messages, context, metadata -> {});
    }

    /** Supplies authorized, row-free metadata before loading rows; rejection aborts the load. */
    @Override
    public QuerySnapshotBo resolve(
            String resultId,
            List<Msg> messages,
            ToolCallContext context,
            Consumer<QuerySnapshotBo> beforeLoad) {
        return resolve(resultId, messages, context, true, beforeLoad);
    }

    /** Resolves authorized provenance without reading or retaining result rows. */
    @Override
    public QuerySnapshotBo resolveMetadata(
            String resultId, List<Msg> messages, ToolCallContext context) {
        return resolve(resultId, messages, context, false, metadata -> {});
    }

    private QuerySnapshotBo resolve(
            String resultId,
            List<Msg> messages,
            ToolCallContext context,
            boolean includeRows,
            Consumer<QuerySnapshotBo> beforeLoad) {
        var stored = snapshots.findMetadata(resultId, context);
        if (stored.isPresent()) {
            var snapshot = authorize(stored.get(), context);
            beforeLoad.accept(snapshot);
            return includeRows ? files.loadRows(snapshot) : snapshot;
        }
        // 旧内联快照没有独立归属文件，必须以会话所有者校验补齐相同边界。
        ownership.requireOwnership(AccessScope.ownedBy(context.userId()), context.sessionId());
        var block = find(resultId, QuerySnapshotBo.METADATA_KEY, messages);
        var reference = (Map<?, ?>) block.getMetadata().get(QuerySnapshotBo.METADATA_KEY);
        if (Boolean.TRUE.equals(reference.get("storedExternally"))) {
            throw BusinessErrorBuilder.forType(ErrorType.RESULT_UNAVAILABLE).toException();
        }
        var snapshot = converter.toLegacyMetadata(reference, block.getMetadata());
        var metadata = authorize(snapshot, context);
        beforeLoad.accept(metadata);
        return includeRows ? converter.withLegacyRows(metadata, reference) : metadata;
    }

    /** 使用文件元信息校验归属和当前权限，不为下载重新加载数据行。 */
    @Override
    public Path resolveDownload(String resultId, Optional<String> format, UserContextBo user) {
        AccessScope scope =
                Boolean.TRUE.equals(user.superAdmin())
                        ? AccessScope.all()
                        : AccessScope.ownedBy(user.userId());
        var metadata = snapshots.requireAccessible(resultId, scope);
        ownership.requireOwnership(scope, metadata.sessionId());
        var context =
                ToolCallContext.builder()
                        .sessionId(metadata.sessionId())
                        .userId(user.userId())
                        .datasourceIds(
                                dataPermissions.accessibleDatasourceIds(user).stream().toList())
                        .build();
        authorize(snapshots.describe(metadata), context);
        String selectedFormat =
                format.filter(StringUtils::hasText)
                        .or(() -> Optional.ofNullable(metadata.outputFormat()))
                        .orElse("csv");
        return exports.requireFile(resultId, selectedFormat);
    }

    private QuerySnapshotBo authorize(QuerySnapshotBo snapshot, ToolCallContext context) {
        var source = snapshot.source();
        var datasource =
                dataPermissions.requireActiveDatasource(
                        permissions.user(context.userId()),
                        source.datasourceId(),
                        context.datasourceIds());
        sqlExecutor.authorizeSelect(
                datasource,
                snapshot.originalSql(),
                context.userId(),
                Optional.ofNullable(source.authorizedColumns())
                        .orElseThrow(
                                () ->
                                        BusinessErrorBuilder.forType(ErrorType.FORBIDDEN)
                                                .toException()));
        if (snapshot.result().truncated()) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("Query result is truncated. Aggregate or filter the SQL first.")
                    .toException();
        }
        return snapshot;
    }

    @Override
    public ToolResultBlock find(String resultId, String metadataKey, List<Msg> messages) {
        Set<String> names =
                ChartPayloadBo.METADATA_KEY.equals(metadataKey)
                        ? Set.of("generate_chart")
                        : Set.of(
                                ToolCallConstants.PREVIEW_DATA,
                                ToolCallConstants.LEGACY_EXECUTE_SQL,
                                "execute_python");
        if (StringUtils.hasText(resultId)) {
            for (Msg message : messages) {
                if (message.getRole() != MsgRole.TOOL) continue;
                for (var content : message.getContent()) {
                    if (content instanceof ToolResultBlock block
                            && names.contains(block.getName())
                            && !block.getMetadata().containsKey("errorCode")
                            && (!"execute_python".equals(block.getName())
                                    || Boolean.TRUE.equals(block.getMetadata().get("success")))
                            && block.getMetadata().get(metadataKey) instanceof Map<?, ?> snapshot
                            && resultId.equals(snapshot.get("resultId"))) {
                        return block;
                    }
                }
            }
        }
        throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                .message(
                        "Result not found in this conversation. Execute the source tool first and"
                                + " use its Result ID.")
                .toException();
    }
}
