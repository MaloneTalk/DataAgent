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
import io.github.malonetalk.common.ToolCallConstants;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.helper.asset.ToolResultHistory;
import io.github.malonetalk.model.bo.AccessScope;
import io.github.malonetalk.model.bo.QuerySnapshotBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.converter.ResultSnapshotConverter;
import io.github.malonetalk.service.asset.QueryResultService;
import io.github.malonetalk.service.asset.ResultAccessService;
import io.github.malonetalk.service.asset.ResultSnapshotService;
import io.github.malonetalk.service.permission.SessionOwnershipService;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Resolves the existing conversation snapshots for Python, charts and reports. */
@Service
@RequiredArgsConstructor
public class QueryResultServiceImpl implements QueryResultService {
    private final ResultAccessService access;
    private final ResultSnapshotConverter converter;
    private final ResultSnapshotService snapshots;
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
            var snapshot = access.authorize(stored.get(), context);
            beforeLoad.accept(snapshot);
            return includeRows ? snapshots.loadRows(snapshot, context) : snapshot;
        }
        // 旧内联快照没有独立归属文件，必须以会话所有者校验补齐相同边界。
        ownership.requireOwnership(AccessScope.ownedBy(context.userId()), context.sessionId());
        var block =
                ToolResultHistory.find(
                        resultId,
                        QuerySnapshotBo.METADATA_KEY,
                        messages,
                        Set.of(
                                ToolCallConstants.PREVIEW_DATA,
                                ToolCallConstants.LEGACY_EXECUTE_SQL,
                                "execute_python"));
        var reference = (Map<?, ?>) block.getMetadata().get(QuerySnapshotBo.METADATA_KEY);
        if (Boolean.TRUE.equals(reference.get("storedExternally"))) {
            throw BusinessErrorBuilder.forType(ErrorType.RESULT_UNAVAILABLE).toException();
        }
        var snapshot = converter.toLegacyMetadata(reference, block.getMetadata());
        var metadata = access.authorize(snapshot, context);
        beforeLoad.accept(metadata);
        return includeRows ? converter.withLegacyRows(metadata, reference) : metadata;
    }
}
