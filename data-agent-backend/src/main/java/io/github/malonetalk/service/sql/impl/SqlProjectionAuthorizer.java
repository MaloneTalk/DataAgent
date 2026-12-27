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

import static io.github.malonetalk.helper.sql.SqlExpressionHelper.hasDatabaseQualifier;
import static io.github.malonetalk.utils.SemanticUtils.normalizeIdentifier;

import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.helper.permission.RowPolicyHelper;
import io.github.malonetalk.helper.semantic.SemanticAvailabilityHelper;
import io.github.malonetalk.helper.sql.SqlExpressionHelper;
import io.github.malonetalk.infrastructure.datasource.DataSourceType;
import io.github.malonetalk.model.bo.DataPermissionScopeBo;
import io.github.malonetalk.model.bo.RowPolicyBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.converter.RowPermissionConverter;
import io.github.malonetalk.model.po.ColumnInfo;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.service.semantic.SemanticMetadataQueryService;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import lombok.Getter;
import lombok.experimental.Accessors;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.expression.Alias;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.JdbcNamedParameter;
import net.sf.jsqlparser.expression.operators.conditional.AndExpression;
import net.sf.jsqlparser.expression.operators.relational.EqualsTo;
import net.sf.jsqlparser.expression.operators.relational.InExpression;
import net.sf.jsqlparser.expression.operators.relational.ParenthesedExpressionList;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.schema.Table;
import net.sf.jsqlparser.statement.select.FromItem;
import net.sf.jsqlparser.statement.select.ParenthesedSelect;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.statement.select.SetOperationList;

/** 单次授权的访问者：登记作用域、校验字段并把物理表替换为授权列投影，状态不跨请求共享。 */
@Accessors(fluent = true)
final class SqlProjectionAuthorizer {
    private final UserContextBo user;
    @Getter private final Map<String, List<RowPolicyBo.Resolved>> appliedRows = new HashMap<>();
    @Getter private final Map<String, Object> parameters = new HashMap<>();
    private final SemanticMetadataQueryService semanticMetadata;
    private final DataPermissionScopeBo scope;
    private final Integer datasourceId;
    private final String identifierQuote;
    private final Map<String, Set<String>> previousColumns;
    private final Map<String, List<ColumnInfo>> visibleColumns = new HashMap<>();

    SqlProjectionAuthorizer(
            SemanticMetadataQueryService semanticMetadata,
            DataPermissionScopeBo scope,
            DatasourcePo datasource,
            Map<String, Set<String>> previousColumns,
            UserContextBo user) {
        this.user = user;
        this.semanticMetadata = semanticMetadata;
        this.scope = scope;
        this.previousColumns = previousColumns;
        this.datasourceId = datasource.getId();
        var type =
                DataSourceType.fromCode(datasource.getType())
                        .orElseThrow(
                                () ->
                                        BusinessErrorBuilder.forType(
                                                        ErrorType.UNSUPPORTED_DATASOURCE_TYPE)
                                                .toException());
        this.identifierQuote = type.identifierQuote();
    }

    void authorize(Select select) {
        inspect(select, Optional.empty());
    }

    private SqlQueryScope inspect(Select select, Optional<SqlQueryScope> parent) {
        if (select.getWithItemsList() != null && !select.getWithItemsList().isEmpty())
            throw unsupported(); // MySQL 5.7 does not support CTEs.
        SqlQueryScope query;
        if (select.getClass() == PlainSelect.class) {
            query = inspectPlainSelect((PlainSelect) select, parent);
        } else if (select.getClass() == ParenthesedSelect.class) {
            query = inspect(((ParenthesedSelect) select).getSelect(), parent);
        } else if (select.getClass() == SetOperationList.class) {
            query = new SqlQueryScope(parent);
            var branches = ((SetOperationList) select).getSelects();
            for (int i = 0; i < branches.size(); i++) {
                var branch = inspect(branches.get(i), parent);
                if (i == 0) query.outputColumns.addAll(branch.outputColumns);
            }
        } else {
            throw unsupported();
        }
        SqlSelectExpressions.inspectPagination(select, expressions(query, query::requireColumn));
        SqlSelectExpressions.inspectOrdering(select, expressions(query, query::requireOrderColumn));
        return query;
    }

    private SqlExpressionHelper expressions(SqlQueryScope query, Consumer<Column> columns) {
        return new SqlExpressionHelper(columns, nested -> inspect(nested, Optional.of(query)));
    }

    private SqlQueryScope inspectPlainSelect(PlainSelect select, Optional<SqlQueryScope> parent) {
        requireSupportedProjection(select);
        var query = new SqlQueryScope(parent);
        var expressions = expressions(query, query::requireColumn);
        if (select.getFromItem() != null) select.setFromItem(project(select.getFromItem(), query));
        if (select.getJoins() != null) {
            select.getJoins()
                    .forEach(
                            join -> {
                                join.setRightItem(project(join.getRightItem(), query));
                                if (join.getOnExpressions() != null)
                                    join.getOnExpressions().forEach(expressions::inspect);
                                if (join.getUsingColumns() != null)
                                    join.getUsingColumns().forEach(query::requireColumn);
                            });
        }
        select.getSelectItems()
                .forEach(
                        item -> {
                            int before = parameters.size();
                            expressions.inspect(item.getExpression());
                            // 部分驱动把无别名表达式原文作为列名，不能让内嵌子查询的权限条件进入预览和导出。
                            if (item.getAlias() == null && parameters.size() != before)
                                throw BusinessErrorBuilder.forType(
                                                ErrorType.SQL_SUBQUERY_ALIAS_REQUIRED)
                                        .toException();
                            query.addOutput(item);
                        });
        expressions.inspect(select.getWhere());
        SqlSelectExpressions.inspectGrouping(
                select, expressions(query, query::requireGroupingColumn));
        return query;
    }

    private void requireSupportedProjection(PlainSelect select) {
        if (select.getIntoTables() != null || select.getIntoTempTable() != null) throw denied();
        if (select.getTop() != null
                || select.getSkip() != null
                || select.getFirst() != null
                || select.getOracleHierarchical() != null
                || select.getPreferringClause() != null) throw unsupported();
        if (select.getDistinct() != null && select.getDistinct().getOnSelectItems() != null)
            throw unsupported();
        if (select.getWindowDefinitions() != null && !select.getWindowDefinitions().isEmpty())
            throw unsupported();
        if (select.getQualify() != null) throw unsupported();
    }

    private FromItem project(FromItem source, SqlQueryScope query) {
        if (source instanceof ParenthesedSelect nested) {
            // MySQL 5.7 derived tables cannot reference outer query sources.
            var derived = inspect(nested, Optional.empty());
            var alias =
                    Optional.ofNullable(nested.getAlias())
                            .orElseThrow(SqlProjectionAuthorizer::denied);
            query.addSource(alias.getName(), derived.outputColumns, Set.of());
            return source;
        }
        if (!(source instanceof Table table)) throw unsupported();
        if (hasDatabaseQualifier(table)) throw denied();
        String name = scope.requireTable(table.getName());
        var columns = authorizedColumns(name);
        query.addSource(
                table.getAlias() == null ? table.getName() : table.getAlias().getName(),
                columns.stream().map(ColumnInfo::getColumnName).collect(Collectors.toSet()),
                scope.hidden(name),
                previousColumns.getOrDefault(normalizeIdentifier(name), Set.of()));
        return restrictTable(table, name, columns);
    }

    private List<ColumnInfo> authorizedColumns(String name) {
        return visibleColumns.computeIfAbsent(
                name,
                tableName -> {
                    var columns = semanticMetadata.columns(datasourceId, tableName);
                    // 校验过滤字段须使用完整元数据，随后才剔除隐藏列。
                    appliedRows.put(tableName, resolveRows(tableName, columns));
                    return columns.stream()
                            .filter(SemanticAvailabilityHelper::hasPhysicalColumn)
                            .filter(c -> scope.canColumn(tableName, c.getColumnName()))
                            .toList();
                });
    }

    private List<RowPolicyBo.Resolved> resolveRows(String table, List<ColumnInfo> columns) {
        // 托管 CSV 中超级管理员仍受就绪表范围限制，但不绑定普通角色的行权限。
        if (Boolean.TRUE.equals(user.superAdmin())) return List.of();
        var policy =
                Optional.ofNullable(scope.rowPolicies().get(table))
                        .orElseThrow(SqlProjectionAuthorizer::invalidPolicy);
        if (policy.mode() == RowPolicyBo.Mode.ALL) return List.of();
        if (policy.mode() != RowPolicyBo.Mode.FILTERED || policy.conditions().isEmpty())
            throw invalidPolicy();
        try {
            return policy.conditions().stream()
                    .map(
                            condition ->
                                    RowPermissionConverter.toResolved(
                                            condition,
                                            RowPolicyHelper.requireType(condition, columns),
                                            user.userId()))
                    .toList();
        } catch (BusinessException ex) {
            // 配置管理员可见具体校验原因，查询用户只能获知当前表不可用。
            throw switch (ex.getErrorCode()) {
                case ROW_POLICY_COLUMN_UNAVAILABLE,
                        ROW_POLICY_TYPE_UNSUPPORTED,
                        ROW_POLICY_VALUE_INVALID ->
                        BusinessErrorBuilder.forType(ErrorType.ROW_POLICY_UNAVAILABLE)
                                .cause(ex)
                                .toException();
                default -> ex;
            };
        }
    }

    private Expression predicate(RowPolicyBo.Resolved condition) {
        var column = new Column(quote(condition.column()));
        var values =
                condition.values().stream()
                        .map(
                                value -> {
                                    if (parameters.size() >= RowPolicyBo.MAX_PARAMETERS)
                                        throw BusinessErrorBuilder.forType(
                                                        ErrorType.ROW_POLICY_LIMIT_EXCEEDED)
                                                .toException();
                                    String key = "row_" + parameters.size();
                                    parameters.put(key, value);
                                    return new JdbcNamedParameter(key);
                                })
                        .toList();
        return condition.operator() == RowPolicyBo.Operator.EQ
                ? new EqualsTo(column, values.get(0))
                : new InExpression(column, new ParenthesedExpressionList<>(values));
    }

    private static BusinessException invalidPolicy() {
        return BusinessErrorBuilder.forType(ErrorType.ROW_POLICY_UNAVAILABLE).toException();
    }

    private FromItem restrictTable(Table table, String name, List<ColumnInfo> columns) {
        String projection =
                columns.stream()
                        .map(c -> quote(c.getColumnName()))
                        .collect(Collectors.joining(", "));
        if (projection.isEmpty()) throw denied();
        try {
            ParenthesedSelect restricted = new ParenthesedSelect();
            var projectionSql =
                    (PlainSelect)
                            CCJSqlParserUtil.parse("SELECT " + projection + " FROM " + quote(name));
            // 每处物理来源独立过滤，保留 LEFT JOIN 的左表行和外层聚合语义。
            appliedRows.get(name).stream()
                    .map(this::predicate)
                    .reduce(AndExpression::new)
                    .ifPresent(projectionSql::setWhere);
            restricted.setSelect(projectionSql);
            restricted.setAlias(
                    table.getAlias() == null
                            ? new Alias(table.getName(), false)
                            : table.getAlias());
            return restricted;
        } catch (JSQLParserException ex) {
            throw denied();
        }
    }

    private String quote(String identifier) {
        return identifierQuote
                + identifier.replace(identifierQuote, identifierQuote + identifierQuote)
                + identifierQuote;
    }

    Map<String, List<ColumnInfo>> visibleColumns() {
        return visibleColumns;
    }

    private static BusinessException denied() {
        return BusinessErrorBuilder.forType(ErrorType.FORBIDDEN)
                .message("SQL references inaccessible data.")
                .toException();
    }

    private static BusinessException unsupported() {
        return BusinessErrorBuilder.forType(ErrorType.SQL_SYNTAX_UNSUPPORTED).toException();
    }
}
