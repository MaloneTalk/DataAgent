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
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.AuthorizedSqlBo;
import io.github.malonetalk.model.bo.QuerySnapshotBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.service.asset.ResultAccessService;
import io.github.malonetalk.service.permission.DataPermissionService;
import io.github.malonetalk.service.permission.PermissionService;
import io.github.malonetalk.service.sql.SqlExecutionService;
import java.util.HashMap;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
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
    public Consumer<QuerySnapshotBo> evidenceAuthorizer(
            UserContextBo user, Set<Integer> datasourceIds) {
        var active = new HashMap<Integer, DatasourcePo>();
        Function<Integer, DatasourcePo> activeSource =
                id ->
                        active.computeIfAbsent(
                                id,
                                key ->
                                        dataPermissions.requireActiveDatasource(
                                                user, key, datasourceIds));
        return snapshot -> requireSource(snapshot, user, activeSource, true);
    }

    @Override
    public QuerySnapshotBo authorize(QuerySnapshotBo snapshot, ToolCallContext context) {
        var user = permissions.user(context.userId());
        requireSource(
                snapshot,
                user,
                id -> dataPermissions.requireActiveDatasource(user, id, context.datasourceIds()),
                false);
        if (snapshot.result().truncated()) {
            throw BusinessErrorBuilder.forType(ErrorType.RESULT_LIMIT_EXCEEDED)
                    .message("Query result is truncated. Aggregate or filter the SQL first.")
                    .toException();
        }
        return snapshot;
    }

    /** 执行证据和数据复用共享来源检查，缺失历史授权信息时拒绝使用快照。 */
    private void requireSource(
            QuerySnapshotBo snapshot,
            UserContextBo user,
            Function<Integer, DatasourcePo> resolve,
            boolean evidence) {
        var source = snapshot.source();
        if (source == null || source.datasourceId() == null || snapshot.originalSql() == null)
            throw BusinessErrorBuilder.forType(ErrorType.FORBIDDEN).toException();
        var previous =
                Optional.ofNullable(source.authorizedColumns())
                        .orElseThrow(
                                () ->
                                        BusinessErrorBuilder.forType(ErrorType.FORBIDDEN)
                                                .toException());
        var current =
                sqlExecution.authorizeSelect(
                        resolve.apply(source.datasourceId()),
                        snapshot.originalSql(),
                        user.userId(),
                        previous);
        // 旧版无行摘要时，只有当前查询所有来源均不限行才能复用。聚合后的旧结果无法再安全过滤。
        boolean legacy = source.rowScopeVersion() == null && source.rowScopeHash() == null;
        if (!legacy
                && (!Integer.valueOf(1).equals(source.rowScopeVersion())
                        || source.rowScopeHash() == null))
            throw BusinessErrorBuilder.forType(ErrorType.ROW_SCOPE_CHANGED).toException();
        String expected = legacy ? AuthorizedSqlBo.ALL_ROWS : source.rowScopeHash();
        if (!Boolean.TRUE.equals(user.superAdmin()) && !current.rowScopeHash().equals(expected))
            throw BusinessErrorBuilder.forType(ErrorType.ROW_SCOPE_CHANGED).toException();
        // 证据含执行时的完整投影，即使原查询没有显式引用后来隐藏的列，也不能展示这些列名。
        if (evidence
                && previous.entrySet().stream()
                        .anyMatch(
                                entry ->
                                        !current.authorizedColumns()
                                                .getOrDefault(entry.getKey(), Set.of())
                                                .containsAll(entry.getValue())))
            throw BusinessErrorBuilder.forType(ErrorType.FORBIDDEN).toException();
    }
}
