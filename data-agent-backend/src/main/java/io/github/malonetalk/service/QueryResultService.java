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
import io.github.malonetalk.agent.ToolCallContext;
import io.github.malonetalk.agent.datasource.SqlExecutor;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.model.bo.ChartPayloadBo;
import io.github.malonetalk.model.bo.QuerySnapshotBo;
import io.github.malonetalk.model.bo.SqlToolMetadataBo;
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

    public QuerySnapshotBo resolve(String resultId, List<Msg> messages, ToolCallContext context) {
        var block = find(resultId, QuerySnapshotBo.METADATA_KEY, messages);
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
        return snapshot.toBuilder().source(source).build();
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
