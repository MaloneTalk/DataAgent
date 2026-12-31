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
package io.github.malonetalk.service.sql.impl;

import static io.github.malonetalk.helper.sql.SqlExpressionHelper.hasDatabaseQualifier;
import static io.github.malonetalk.utils.SemanticUtils.normalizeIdentifier;

import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorHints;
import io.github.malonetalk.exception.ErrorMessages;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.helper.semantic.JoinRelationHelper;
import io.github.malonetalk.helper.sql.SqlExpressionHelper;
import io.github.malonetalk.mapper.LogicalTableRelationMapper;
import io.github.malonetalk.model.po.ColumnInfo;
import io.github.malonetalk.model.po.LogicalTableRelation;
import io.github.malonetalk.service.semantic.SemanticMetadataQueryService;
import io.github.malonetalk.service.sql.SqlJoinValidationService;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.operators.conditional.AndExpression;
import net.sf.jsqlparser.expression.operators.relational.EqualsTo;
import net.sf.jsqlparser.expression.operators.relational.ParenthesedExpressionList;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.schema.Table;
import net.sf.jsqlparser.statement.select.FromItem;
import net.sf.jsqlparser.statement.select.Join;
import net.sf.jsqlparser.statement.select.ParenthesedSelect;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.statement.select.SetOperationList;
import org.springframework.stereotype.Service;

/** Validate approved JOIN paths before execution, preserving the base table's row grain. */
@Service
@RequiredArgsConstructor
public class SqlJoinValidationServiceImpl implements SqlJoinValidationService {
    private final SemanticMetadataQueryService semanticMetadata;
    private final LogicalTableRelationMapper relations;
    private final JoinRelationHelper joinPolicy;

    @Override
    public void validate(Integer datasourceId, Select select) {
        if (select.getWithItemsList() != null && !select.getWithItemsList().isEmpty()) {
            throw blocked(ErrorMessages.SQL_CTE_UNSUPPORTED, ErrorHints.SQL_USE_MYSQL57_SELECT);
        }
        var expressions =
                new SqlExpressionHelper(column -> {}, nested -> validate(datasourceId, nested));
        if (select instanceof PlainSelect query) {
            validateJoins(datasourceId, query);
            if (query.getFromItem() instanceof ParenthesedSelect nested)
                validate(datasourceId, nested);
            query.getSelectItems().forEach(item -> expressions.inspect(item.getExpression()));
            expressions.inspect(query.getWhere());
            SqlSelectExpressions.inspectGrouping(query, expressions);
        } else if (select instanceof ParenthesedSelect nested) {
            validate(datasourceId, nested.getSelect());
        } else if (select instanceof SetOperationList union) {
            union.getSelects().forEach(branch -> validate(datasourceId, branch));
        } else {
            throw blocked(
                    ErrorMessages.SQL_QUERY_STRUCTURE_UNSUPPORTED, ErrorHints.SQL_USE_PLAIN_SELECT);
        }
        SqlSelectExpressions.inspectOrdering(select, expressions);
        SqlSelectExpressions.inspectPagination(select, expressions);
    }

    private void validateJoins(Integer datasourceId, PlainSelect query) {
        if (query.getJoins() == null || query.getJoins().isEmpty()) return;
        Table base = requireTable(query.getFromItem());
        Map<String, String> sources = new HashMap<>();
        sources.put(alias(base), normalizeIdentifier(base.getName()));
        var approved =
                relations.selectByDatasourceId(datasourceId).stream()
                        .filter(relation -> Boolean.TRUE.equals(relation.getIsEnabled()))
                        .toList();
        var metadata = semanticMetadata.columns(datasourceId);
        for (Join join : query.getJoins()) {
            requireSupportedJoin(join);
            Table target = requireTable(join.getRightItem());
            String name = normalizeIdentifier(target.getName());
            if (sources.containsKey(alias(target)) || sources.containsValue(name)) {
                throw blocked(
                        ErrorMessages.SQL_JOIN_REPEATED_SOURCE, ErrorHints.SQL_SPLIT_SELF_JOINS);
            }
            Set<Set<String>> keys = new HashSet<>();
            if (join.getOnExpressions() != null)
                join.getOnExpressions().forEach(on -> collectKeys(on, keys));
            requireApprovedRelation(target, sources, approved, keys);
            requirePrimaryKey(name, alias(target), keys, metadata);
            sources.put(alias(target), name);
        }
    }

    /** 每条边必须完整匹配已启用且保持行粒度的关系，匹配后才将目标表加入作用域。 */
    private void requireApprovedRelation(
            Table target,
            Map<String, String> sources,
            List<LogicalTableRelation> approved,
            Set<Set<String>> keys) {
        for (var source : sources.entrySet()) {
            for (var relation : approved) {
                if (matches(relation, source, target, keys)) return;
            }
        }
        throw blocked(
                ErrorMessages.SQL_JOIN_RELATION_NOT_APPROVED.formatted(target.getName()),
                ErrorHints.SQL_USE_APPROVED_JOIN_KEYS);
    }

    private void requireSupportedJoin(Join join) {
        if (join.isSimple()
                || join.isCross()
                || join.isRight()
                || join.isFull()
                || join.isNatural()
                || join.isApply()
                || join.isSemi()
                || join.isStraight()
                || join.isGlobal()
                || join.isWindowJoin()
                || join.isOuter() && !join.isLeft()
                || join.getUsingColumns() != null && !join.getUsingColumns().isEmpty()) {
            throw blocked(
                    ErrorMessages.SQL_JOIN_TYPE_UNSUPPORTED, ErrorHints.SQL_USE_EXPLICIT_JOIN_KEYS);
        }
    }

    private void collectKeys(Expression expression, Set<Set<String>> keys) {
        if (expression instanceof AndExpression and) {
            collectKeys(and.getLeftExpression(), keys);
            collectKeys(and.getRightExpression(), keys);
        } else if (expression instanceof ParenthesedExpressionList<?> parentheses
                && parentheses.size() == 1) {
            collectKeys(parentheses.get(0), keys);
        } else if (expression instanceof EqualsTo equals
                && equals.getLeftExpression() instanceof Column left
                && equals.getRightExpression() instanceof Column right
                && left.getTable() != null
                && right.getTable() != null) {
            keys.add(
                    Set.copyOf(
                            List.of(
                                    normalizeIdentifier(left.toString()),
                                    normalizeIdentifier(right.toString()))));
        } else {
            throw blocked(
                    ErrorMessages.SQL_JOIN_ROW_PRESERVATION_UNPROVEN,
                    ErrorHints.SQL_USE_CONJUNCTIVE_JOIN_KEYS);
        }
    }

    private boolean matches(
            LogicalTableRelation relation,
            Map.Entry<String, String> source,
            Table target,
            Set<Set<String>> keys) {
        String sourceName = source.getValue();
        String targetName = normalizeIdentifier(target.getName());
        boolean forward =
                normalizeIdentifier(relation.getSourceTableName()).equals(sourceName)
                        && normalizeIdentifier(relation.getTargetTableName()).equals(targetName);
        boolean reverse =
                normalizeIdentifier(relation.getTargetTableName()).equals(sourceName)
                        && normalizeIdentifier(relation.getSourceTableName()).equals(targetName);
        if (!forward && !reverse) return false;
        var step = joinPolicy.describe(relation, forward).filter(joinPolicy::preservesRows);
        if (step.isEmpty()) return false;
        for (var pair : step.get().columnPairs()) {
            String left = source.getKey() + "." + normalizeIdentifier(pair.from());
            String right = alias(target) + "." + normalizeIdentifier(pair.to());
            if (!keys.contains(Set.of(left, right))) return false;
        }
        return true;
    }

    private void requirePrimaryKey(
            String table, String targetAlias, Set<Set<String>> keys, List<ColumnInfo> metadata) {
        var joinedKeys =
                keys.stream()
                        .filter(pair -> pair.size() == 2)
                        .filter(
                                pair ->
                                        pair.stream()
                                                .anyMatch(
                                                        key -> !key.startsWith(targetAlias + ".")))
                        .flatMap(Set::stream)
                        .filter(key -> key.startsWith(targetAlias + "."))
                        .map(key -> key.substring(targetAlias.length() + 1))
                        .toList();
        joinPolicy
                .targetKeyProblem(table, joinedKeys, metadata)
                .ifPresent(
                        problem -> {
                            throw blocked(problem, ErrorHints.SQL_USE_COMPLETE_TARGET_KEY);
                        });
    }

    private Table requireTable(FromItem item) {
        if (item instanceof Table table && !hasDatabaseQualifier(table)) return table;
        throw blocked(
                ErrorMessages.SQL_JOIN_SOURCE_UNSUPPORTED,
                ErrorHints.SQL_USE_CURRENT_SCHEMA_TABLES);
    }

    private String alias(Table table) {
        return normalizeIdentifier(
                table.getAlias() == null ? table.getName() : table.getAlias().getName());
    }

    private BusinessException blocked(String reason, String hint) {
        return BusinessErrorBuilder.forType(ErrorType.SQL_NOT_ALLOWED)
                .message(ErrorMessages.SQL_VALIDATION_BLOCKED.formatted(reason))
                .hint(hint)
                .toException();
    }
}
