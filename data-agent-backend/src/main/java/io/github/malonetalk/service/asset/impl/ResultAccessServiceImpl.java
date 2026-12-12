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
    public QuerySnapshotBo authorize(QuerySnapshotBo snapshot, ToolCallContext context) {
        var source = snapshot.source();
        var datasource =
                dataPermissions.requireActiveDatasource(
                        permissions.user(context.userId()),
                        source.datasourceId(),
                        context.datasourceIds());
        sqlExecution.authorizeSelect(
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
}
