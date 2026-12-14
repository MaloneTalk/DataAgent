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
package io.github.malonetalk.service.sql.impl;

import static io.github.malonetalk.infrastructure.sql.SelectSqlPolicy.applyRowLimit;
import static io.github.malonetalk.infrastructure.sql.SelectSqlPolicy.parseAllowedSelect;

import io.github.malonetalk.infrastructure.sql.SqlExecutor;
import io.github.malonetalk.infrastructure.sql.SqlRowChunkConsumer;
import io.github.malonetalk.model.bo.AuthorizedSqlBo;
import io.github.malonetalk.model.bo.SqlExecutionBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.service.sql.SqlExecutionService;
import io.github.malonetalk.service.sql.SqlJoinValidationService;
import io.github.malonetalk.service.sql.SqlPermissionService;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Authorizes the source SQL before JDBC execution and validates its business JOIN rules. */
@Service
@RequiredArgsConstructor
public class SqlExecutionServiceImpl implements SqlExecutionService {
    private final SqlExecutor executor;
    private final SqlPermissionService sqlPermissions;
    private final SqlJoinValidationService joinValidation;

    @Override
    public SqlExecutionBo executeDetailed(
            DatasourcePo datasource,
            String sql,
            ToolCallContext context,
            int maxRows,
            long maxBytes) {
        return executeAuthorized(
                datasource,
                authorizeSelect(datasource, sql, context.userId()),
                context,
                maxRows,
                maxBytes);
    }

    @Override
    public SqlExecutionBo executeAuthorized(
            DatasourcePo datasource,
            AuthorizedSqlBo authorized,
            ToolCallContext context,
            int maxRows,
            long maxBytes) {
        String executedSql = applyRowLimit(authorized.select(), maxRows);
        return new SqlExecutionBo(
                executedSql,
                executor.execute(datasource, executedSql, context.execution(), maxRows, maxBytes),
                authorized.authorizedColumns());
    }

    @Override
    public void streamAuthorized(
            DatasourcePo datasource,
            AuthorizedSqlBo authorized,
            ToolCallContext context,
            int maxRows,
            int chunkRows,
            int timeoutSeconds,
            SqlRowChunkConsumer consumer) {
        executor.stream(
                datasource,
                authorized.select().toString(),
                context.execution(),
                maxRows,
                chunkRows,
                timeoutSeconds,
                consumer);
    }

    @Override
    public AuthorizedSqlBo authorizeSelect(DatasourcePo datasource, String sql, Integer userId) {
        var authorized = sqlPermissions.authorize(userId, datasource, parseAllowedSelect(sql));
        // Authorization rewrites the AST; validate the original query only after access is checked.
        joinValidation.validate(datasource.getId(), parseAllowedSelect(sql));
        return authorized;
    }

    @Override
    public AuthorizedSqlBo authorizeSelect(
            DatasourcePo datasource,
            String sql,
            Integer userId,
            Map<String, Set<String>> previousColumns) {
        var authorized =
                sqlPermissions.authorize(
                        userId, datasource, parseAllowedSelect(sql), previousColumns);
        joinValidation.validate(datasource.getId(), parseAllowedSelect(sql));
        return authorized;
    }
}
