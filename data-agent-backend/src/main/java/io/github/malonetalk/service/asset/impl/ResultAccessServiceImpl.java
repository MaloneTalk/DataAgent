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

import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.QuerySnapshotBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.service.asset.ResultAccessService;
import io.github.malonetalk.service.permission.DataPermissionService;
import io.github.malonetalk.service.permission.PermissionService;
import io.github.malonetalk.service.sql.SqlExecutionService;
import java.util.Collection;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Rechecks the current source permissions shared by result parsing and downloads. */
@Service
@RequiredArgsConstructor
public class ResultAccessServiceImpl implements ResultAccessService {
    private final PermissionService permissions;
    private final DataPermissionService dataPermissions;
    private final SqlExecutionService sqlExecution;

    @Override
    public ToolCallContext context(String sessionId, UserContextBo user) {
        return ToolCallContext.builder()
                .sessionId(sessionId)
                .userId(user.userId())
                .datasourceIds(dataPermissions.accessibleDatasourceIds(user).stream().toList())
                .build();
    }

    @Override
    public void requireEvidenceAccess(QuerySnapshotBo snapshot, int userId) {
        var user = permissions.user(userId);
        requireSource(snapshot, user, dataPermissions.accessibleDatasourceIds(user));
    }

    @Override
    public QuerySnapshotBo authorize(QuerySnapshotBo snapshot, ToolCallContext context) {
        requireSource(snapshot, permissions.user(context.userId()), context.datasourceIds());
        if (snapshot.result().truncated()) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("Query result is truncated. Aggregate or filter the SQL first.")
                    .toException();
        }
        return snapshot;
    }

    /** 执行证据和数据复用共享来源检查，缺失历史授权信息时拒绝使用快照。 */
    private void requireSource(
            QuerySnapshotBo snapshot, UserContextBo user, Collection<Integer> datasourceIds) {
        var source = snapshot.source();
        if (source == null || source.datasourceId() == null || snapshot.originalSql() == null)
            throw BusinessErrorBuilder.forType(ErrorType.FORBIDDEN).toException();
        var datasource =
                dataPermissions.requireActiveDatasource(user, source.datasourceId(), datasourceIds);
        sqlExecution.authorizeSelect(
                datasource,
                snapshot.originalSql(),
                user.userId(),
                Optional.ofNullable(source.authorizedColumns())
                        .orElseThrow(
                                () ->
                                        BusinessErrorBuilder.forType(ErrorType.FORBIDDEN)
                                                .toException()));
    }
}
