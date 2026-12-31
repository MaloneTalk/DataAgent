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
package io.github.malonetalk.helper.provenance;

import static io.github.malonetalk.utils.SqlIdentifierUtils.unqualifiedKey;

import io.github.malonetalk.model.po.ColumnInfo;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import net.sf.jsqlparser.expression.AnyComparisonExpression;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.ExpressionVisitorAdapter;
import net.sf.jsqlparser.expression.TrimFunction;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.schema.Table;
import net.sf.jsqlparser.statement.select.AllColumns;
import net.sf.jsqlparser.statement.select.AllTableColumns;
import net.sf.jsqlparser.statement.select.FromItem;
import net.sf.jsqlparser.statement.select.Join;
import net.sf.jsqlparser.statement.select.ParenthesedSelect;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.statement.select.SetOperationList;

/** 每次解析独占的访问器状态；相关子查询仅继承可见别名，不共享请求之间的数据。 */
@RequiredArgsConstructor
final class SqlLineageCollector {
    private final Map<String, Map<String, ColumnInfo>> known;
    @Getter private final Map<String, Set<String>> used = new LinkedHashMap<>();
    @Getter private final List<String> warnings = new ArrayList<>();

    void visitSelect(Select select, Map<String, String> inheritedAliases) {
        if (select instanceof ParenthesedSelect parenthesed) {
            visitSelect(parenthesed.getSelect(), inheritedAliases);
        } else if (select instanceof SetOperationList set) {
            set.getSelects().forEach(item -> visitSelect(item, inheritedAliases));
        } else if (select instanceof PlainSelect plain) {
            Map<String, String> aliases = new LinkedHashMap<>();
            addFromItem(plain.getFromItem(), aliases, inheritedAliases);
            collectJoins(plain, aliases, inheritedAliases);
            collectProjection(plain, aliases, inheritedAliases);
            collectClauses(plain, aliases, inheritedAliases);
        }
    }

    private void collectJoins(
            PlainSelect plain, Map<String, String> aliases, Map<String, String> inheritedAliases) {
        if (plain.getJoins() != null) {
            for (Join join : plain.getJoins()) {
                addFromItem(join.getRightItem(), aliases, inheritedAliases);
                if (join.getOnExpressions() != null) {
                    for (Expression on : join.getOnExpressions()) {
                        collect(on, aliases, inheritedAliases);
                    }
                }
                if (join.getUsingColumns() != null) {
                    for (Column column : join.getUsingColumns()) {
                        List<String> matches = matchingTables(column, aliases);
                        matches.forEach(
                                table ->
                                        used.computeIfAbsent(
                                                        table, ignored -> new LinkedHashSet<>())
                                                .add(column.getColumnName()));
                        if (matches.size() < 2) {
                            warnings.add("JOIN USING 字段未能映射到两侧：" + column);
                        }
                    }
                }
                if (join.isNatural()) warnings.add("NATURAL JOIN 字段无法精确识别");
            }
        }
    }

    private void collectProjection(
            PlainSelect plain, Map<String, String> aliases, Map<String, String> inheritedAliases) {
        plain.getSelectItems()
                .forEach(
                        item -> {
                            Expression selected = item.getExpression();
                            if (selected instanceof AllTableColumns allTableColumns) {
                                String table =
                                        aliases.get(
                                                unqualifiedKey(
                                                        allTableColumns.getTable().getName()));
                                if (table == null) {
                                    table =
                                            inheritedAliases.get(
                                                    unqualifiedKey(
                                                            allTableColumns.getTable().getName()));
                                }
                                if (table == null) warnings.add("无法识别通配符来源：" + selected);
                                else expandStar(table);
                            } else if (selected instanceof AllColumns) {
                                aliases.values().stream()
                                        .distinct()
                                        .forEach(table -> expandStar(table));
                            } else {
                                collect(selected, aliases, inheritedAliases);
                            }
                        });
    }

    private void collectClauses(
            PlainSelect plain, Map<String, String> aliases, Map<String, String> inheritedAliases) {
        collect(plain.getWhere(), aliases, inheritedAliases);
        collect(plain.getHaving(), aliases, inheritedAliases);
        if (plain.getGroupBy() != null && plain.getGroupBy().getGroupByExpressionList() != null) {
            plain.getGroupBy()
                    .getGroupByExpressionList()
                    .forEach(
                            expression ->
                                    collect((Expression) expression, aliases, inheritedAliases));
        }
        if (plain.getOrderByElements() != null) {
            plain.getOrderByElements()
                    .forEach(order -> collect(order.getExpression(), aliases, inheritedAliases));
        }
    }

    private void expandStar(String table) {
        Map<String, ColumnInfo> columns = known.get(unqualifiedKey(table));
        if (columns == null || columns.isEmpty()) {
            warnings.add("无法展开 " + table + ".*：缺少列元数据");
            return;
        }
        columns.values()
                .forEach(
                        column ->
                                used.computeIfAbsent(table, ignored -> new LinkedHashSet<>())
                                        .add(column.getColumnName()));
    }

    private void addFromItem(
            FromItem item, Map<String, String> aliases, Map<String, String> inheritedAliases) {
        if (item instanceof Table table) {
            String name = table.getName();
            used.computeIfAbsent(name, ignored -> new LinkedHashSet<>());
            aliases.put(unqualifiedKey(name), name);
            if (table.getAlias() != null) {
                aliases.put(unqualifiedKey(table.getAlias().getName()), name);
            }
        } else if (item instanceof ParenthesedSelect nested) {
            visitSelect(nested.getSelect(), visibleAliases(inheritedAliases, aliases));
            warnings.add("派生表字段未自动映射到物理字段");
        }
    }

    private void collect(
            Expression expression,
            Map<String, String> aliases,
            Map<String, String> inheritedAliases) {
        if (expression == null) return;
        expression.accept(
                new ExpressionVisitorAdapter<Void>() {
                    @Override
                    public <S> Void visit(Select nested, S context) {
                        visitSelect(nested, visibleAliases(inheritedAliases, aliases));
                        return null;
                    }

                    @Override
                    public <S> Void visit(AnyComparisonExpression comparison, S context) {
                        return visit(comparison.getSelect(), context);
                    }

                    @Override
                    public <S> Void visit(TrimFunction trim, S context) {
                        if (trim.getFromExpression() != null)
                            trim.getFromExpression().accept(this, context);
                        return super.visit(trim, context);
                    }

                    @Override
                    public <S> Void visit(Column column, S context) {
                        String field = column.getColumnName();
                        if ("*".equals(field)) {
                            warnings.add("SELECT * 的字段未展开");
                            return null;
                        }
                        String table = resolve(column, aliases, inheritedAliases);
                        if (table == null) {
                            warnings.add("字段无法唯一归属：" + column);
                        } else {
                            used.computeIfAbsent(table, ignored -> new LinkedHashSet<>())
                                    .add(field);
                        }
                        return null;
                    }
                });
    }

    private String resolve(
            Column column, Map<String, String> aliases, Map<String, String> inheritedAliases) {
        if (column.getTable() != null && column.getTable().getName() != null) {
            String alias = unqualifiedKey(column.getTable().getName());
            String table = aliases.get(alias);
            return table != null ? table : inheritedAliases.get(alias);
        }
        List<String> matches = matchingTables(column, aliases);
        if (matches.size() == 1) return matches.get(0);
        if (!matches.isEmpty()) return null;
        List<String> inheritedMatches = matchingTables(column, inheritedAliases);
        return inheritedMatches.size() == 1 ? inheritedMatches.get(0) : null;
    }

    private List<String> matchingTables(Column column, Map<String, String> aliases) {
        return aliases.values().stream()
                .distinct()
                .filter(
                        table ->
                                known.getOrDefault(unqualifiedKey(table), Map.of())
                                        .containsKey(unqualifiedKey(column.getColumnName())))
                .toList();
    }

    private Map<String, String> visibleAliases(
            Map<String, String> inheritedAliases, Map<String, String> aliases) {
        Map<String, String> visible = new LinkedHashMap<>(inheritedAliases);
        visible.putAll(aliases);
        return visible;
    }
}
