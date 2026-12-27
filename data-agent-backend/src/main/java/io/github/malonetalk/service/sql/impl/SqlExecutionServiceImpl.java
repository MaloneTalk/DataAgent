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

import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.infrastructure.sql.SqlExecutor;
import io.github.malonetalk.model.bo.AuthorizedSqlBo;
import io.github.malonetalk.model.bo.SqlExecutionBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.service.sql.SqlExecutionService;
import io.github.malonetalk.service.sql.SqlJoinValidationService;
import io.github.malonetalk.service.sql.SqlPermissionService;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.jdbc.core.SqlParameter;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterUtils;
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
        var authorized = authorizeSelect(datasource, sql, context.userId());
        String executedSql = applyRowLimit(authorized.select(), maxRows);
        var query = bind(executedSql, authorized.rowParameters());
        return new SqlExecutionBo(
                query.sql(),
                executor.execute(
                        datasource,
                        query.sql(),
                        query.values(),
                        context.execution(),
                        maxRows,
                        maxBytes),
                authorized.authorizedColumns(),
                authorized.rowScopeHash());
    }

    private record BoundQuery(String sql, List<Object> values) {}

    /** SELECT 中的子查询可能先于 FROM 出现在最终 SQL，参数必须按输出位置绑定，不能使用授权遍历顺序。 */
    private BoundQuery bind(String sql, Map<String, Object> parameters) {
        if (parameters.isEmpty()) return new BoundQuery(sql, List.of());
        try {
            var parsed = NamedParameterUtils.parseSqlStatement(sql);
            var source = new MapSqlParameterSource(parameters);
            var values = NamedParameterUtils.buildValueArray(parsed, source, null);
            // 每个策略值只分配一个占位符，重复或缺失的参数名都不能执行。
            var names =
                    NamedParameterUtils.buildSqlParameterList(parsed, source).stream()
                            .map(SqlParameter::getName)
                            .collect(Collectors.toSet());
            if (values.length != parameters.size() || !names.equals(parameters.keySet()))
                throw BusinessErrorBuilder.forType(ErrorType.ROW_POLICY_UNAVAILABLE).toException();
            return new BoundQuery(
                    NamedParameterUtils.substituteNamedParameters(parsed, source), List.of(values));
        } catch (InvalidDataAccessApiUsageException ex) {
            throw BusinessErrorBuilder.forType(ErrorType.ROW_POLICY_UNAVAILABLE)
                    .cause(ex)
                    .toException();
        }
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
