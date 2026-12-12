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
package io.github.malonetalk.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.ToolResultBlock;
import io.github.malonetalk.agent.SessionService;
import io.github.malonetalk.agent.ToolCallContext;
import io.github.malonetalk.agent.datasource.SqlExecutor;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.model.bo.ChartPayloadBo;
import io.github.malonetalk.model.bo.QuerySnapshotBo;
import io.github.malonetalk.model.bo.SqlToolMetadataBo;
import io.github.malonetalk.model.bo.UserContextBo;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/** Resolves the existing conversation snapshots for Python, charts and reports. */
@Service
@RequiredArgsConstructor
public class QueryResultService {
    private final PermissionService permissions;
    private final DataPermissionService dataPermissions;
    private final SqlExecutor sqlExecutor;
    private final ObjectMapper objectMapper;
    private final ResultSnapshotService snapshots;
    private final SessionService sessions;

    public QuerySnapshotBo resolve(String resultId, List<Msg> messages, ToolCallContext context) {
        var stored = snapshots.findMetadata(resultId, context);
        if (stored.isPresent()) {
            return snapshots.loadRows(authorize(stored.get(), context));
        }
        var block = find(resultId, QuerySnapshotBo.METADATA_KEY, messages);
        if (block.getMetadata().get(QuerySnapshotBo.METADATA_KEY) instanceof Map<?, ?> reference
                && Boolean.TRUE.equals(reference.get("storedExternally"))) {
            throw BusinessException.of(
                    ErrorCode.BAD_REQUEST,
                    "Result has expired or is unavailable. Execute the source query again for a new"
                            + " Result ID.");
        }
        var snapshot =
                objectMapper.convertValue(
                        block.getMetadata().get(QuerySnapshotBo.METADATA_KEY),
                        QuerySnapshotBo.class);
        var source =
                Optional.ofNullable(snapshot.source())
                        .orElseGet(
                                () ->
                                        objectMapper.convertValue(
                                                block.getMetadata(), SqlToolMetadataBo.class));
        return authorize(snapshot.toBuilder().source(source).build(), context);
    }

    /** Authorizes the file using one metadata lookup without loading its rows. */
    public Path resolveDownload(String resultId, UserContextBo user) {
        var record = snapshots.requireOwned(resultId, user.userId());
        sessions.requireOwnership(user.userId(), record.getSessionId());
        var context =
                ToolCallContext.builder()
                        .sessionId(record.getSessionId())
                        .userId(user.userId())
                        .datasourceIds(
                                dataPermissions.accessibleDatasourceIds(user).stream().toList())
                        .build();
        authorize(snapshots.describe(record), context);
        return snapshots.exportPath(record);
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
                        .orElseThrow(() -> BusinessException.of(ErrorCode.FORBIDDEN)));
        if (snapshot.result().truncated()) {
            throw BusinessException.of(
                    ErrorCode.BAD_REQUEST,
                    "Query result is truncated. Aggregate or filter the SQL first.");
        }
        return snapshot;
    }

    public ToolResultBlock find(String resultId, String metadataKey, List<Msg> messages) {
        Set<String> names =
                ChartPayloadBo.METADATA_KEY.equals(metadataKey)
                        ? Set.of("generate_chart")
                        : Set.of("execute_sql", "execute_python");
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
        throw BusinessException.of(
                ErrorCode.BAD_REQUEST,
                "Result not found in this conversation. Execute the source tool first and use its"
                        + " Result ID.");
    }
}
