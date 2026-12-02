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
package io.github.malonetalk.service.semantic.relation;

import static io.github.malonetalk.utils.SemanticUtils.normalizeIdentifier;

import io.github.malonetalk.convertor.JoinPathConverter;
import io.github.malonetalk.entity.ColumnInfo;
import io.github.malonetalk.entity.TableInfo;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.mapper.ColumnSemanticInfoMapper;
import io.github.malonetalk.mapper.LogicalTableRelationMapper;
import io.github.malonetalk.mapper.TableInfoMapper;
import io.github.malonetalk.model.bo.DataPermissionScopeBo;
import io.github.malonetalk.model.bo.JoinPathResultBo;
import io.github.malonetalk.model.bo.JoinPathResultBo.JoinStep;
import io.github.malonetalk.model.bo.JoinPathResultBo.SearchResult;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.service.csv.CsvAccessService;
import io.github.malonetalk.service.semantic.SemanticAvailabilityHelper;
import io.github.malonetalk.utils.RequestAssert;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class JoinPathService {
    private static final int MAX_TARGETS = 5;
    public static final int MAX_HOPS = 3;
    private static final int MAX_CANDIDATES = 3;
    private static final int MAX_PATHS_PER_TARGET = 32;
    private static final int MAX_COMBINATIONS = 1000;
    private static final int MAX_EXPANSIONS = 10000;

    private final TableInfoMapper tables;
    private final ColumnSemanticInfoMapper columns;
    private final LogicalTableRelationMapper relations;
    private final CsvAccessService csvAccess;
    private final JoinRelationPolicy policy;
    private final JoinPathConverter converter;

    public JoinPathResultBo findPaths(
            DatasourcePo datasource,
            String baseTable,
            List<String> targetTables,
            DataPermissionScopeBo scope) {
        String baseName = authorizeName(baseTable, scope);
        RequestAssert.requireNotEmpty(targetTables, "target_tables cannot be empty.");
        if (targetTables.size() > MAX_TARGETS) {
            throw BusinessException.of(
                    ErrorCode.BAD_REQUEST, "At most 5 target tables are supported.");
        }
        var targetNames =
                targetTables.stream().map(name -> authorizeName(name, scope)).distinct().toList();
        var ready = csvAccess.readyFilter(datasource);
        var available =
                tables.selectByDatasourceId(datasource.getId()).stream()
                        .filter(SemanticAvailabilityHelper::isTableAvailable)
                        .filter(
                                table ->
                                        scope.canTable(table.getTableName())
                                                && ready.test(table.getTableName()))
                        .collect(Collectors.toMap(TableInfo::getId, table -> table));
        var byName =
                available.values().stream()
                        .collect(
                                Collectors.toMap(
                                        table -> normalizeIdentifier(table.getTableName()),
                                        table -> table));
        TableInfo base = requireAvailable(baseName, byName);
        Set<Integer> targets =
                targetNames.stream()
                        .map(name -> requireAvailable(name, byName).getId())
                        .collect(Collectors.toCollection(LinkedHashSet::new));
        targets.remove(base.getId());
        if (targets.isEmpty()) {
            throw BusinessException.of(
                    ErrorCode.BAD_REQUEST,
                    "Include at least one target different from the base table.");
        }
        var metadata = columns.selectByDatasourceId(datasource.getId());
        var visibleColumns = visibleColumns(metadata, available, scope);
        var graph = buildGraph(datasource.getId(), available, visibleColumns);
        Set<JoinStep> allowed =
                graph.values().stream()
                        .flatMap(List::stream)
                        .filter(step -> policy.problems(step, metadata).isEmpty())
                        .collect(Collectors.toSet());
        graph.values()
                .forEach(
                        edges ->
                                edges.sort(
                                        Comparator.<JoinStep, Boolean>comparing(
                                                        step -> !allowed.contains(step))
                                                .thenComparing(JoinStep::relationId)));
        return converter.toResult(
                base, targets, available, metadata, search(base.getId(), targets, graph, allowed));
    }

    private Map<Integer, List<JoinStep>> buildGraph(
            Integer datasourceId,
            Map<Integer, TableInfo> available,
            Map<Integer, Set<String>> visibleColumns) {
        Map<Integer, List<JoinStep>> graph = new HashMap<>();
        for (var relation : relations.selectByDatasourceId(datasourceId)) {
            if (!available.containsKey(relation.getSourceTableId())
                    || !available.containsKey(relation.getTargetTableId())
                    || relation.getSourceTableId().equals(relation.getTargetTableId())) continue;
            for (boolean forward : List.of(true, false)) {
                policy.describe(relation, forward)
                        .filter(step -> visibleKeys(step, visibleColumns))
                        .ifPresent(
                                step ->
                                        graph.computeIfAbsent(
                                                        step.fromTableId(), id -> new ArrayList<>())
                                                .add(step));
            }
        }
        return graph;
    }

    private String authorizeName(String name, DataPermissionScopeBo scope) {
        return normalizeIdentifier(
                scope.requireTable(
                        RequestAssert.requireNotBlank(name, "Table name cannot be blank.")));
    }

    private TableInfo requireAvailable(String name, Map<String, TableInfo> available) {
        return Optional.ofNullable(available.get(name))
                .orElseThrow(
                        () ->
                                BusinessException.of(
                                        ErrorCode.RESOURCE_NOT_FOUND,
                                        "Requested table is unavailable. Synchronize schema and"
                                                + " check visibility."));
    }

    private Map<Integer, Set<String>> visibleColumns(
            List<ColumnInfo> metadata,
            Map<Integer, TableInfo> available,
            DataPermissionScopeBo scope) {
        return metadata.stream()
                .filter(column -> available.containsKey(column.getTableId()))
                .filter(SemanticAvailabilityHelper::isColumnAvailable)
                .filter(
                        column ->
                                scope.canColumn(
                                        available.get(column.getTableId()).getTableName(),
                                        column.getColumnName()))
                .collect(
                        Collectors.groupingBy(
                                ColumnInfo::getTableId,
                                Collectors.mapping(
                                        column -> normalizeIdentifier(column.getColumnName()),
                                        Collectors.toSet())));
    }

    private boolean visibleKeys(JoinStep step, Map<Integer, Set<String>> visible) {
        return step.columnPairs().stream()
                .allMatch(
                        pair ->
                                visible.getOrDefault(step.fromTableId(), Set.of())
                                                .contains(normalizeIdentifier(pair.from()))
                                        && visible.getOrDefault(step.toTableId(), Set.of())
                                                .contains(normalizeIdentifier(pair.to())));
    }

    private SearchResult search(
            Integer base,
            Set<Integer> targets,
            Map<Integer, List<JoinStep>> graph,
            Set<JoinStep> allowed) {
        var budget = new Budget();
        var order =
                Comparator.<List<JoinStep>, Boolean>comparing(plan -> !allowed.containsAll(plan))
                        .thenComparingInt(List::size)
                        .thenComparing(this::key);
        List<List<JoinStep>> plans = List.of(List.of());
        for (Integer target : targets) {
            if (plans.stream().allMatch(plan -> covers(plan, target))) continue;
            var paths = paths(base, target, graph, budget);
            paths.sort(order);
            plans = combine(plans, paths, target, budget, order);
            if (plans.isEmpty()) break;
        }
        if (plans.size() > MAX_CANDIDATES) budget.truncated = true;
        return new SearchResult(
                plans.stream().sorted(order).limit(MAX_CANDIDATES).toList(), budget.truncated);
    }

    private List<List<JoinStep>> paths(
            Integer base, Integer target, Map<Integer, List<JoinStep>> graph, Budget budget) {
        var queue = new ArrayDeque<List<JoinStep>>();
        queue.add(List.of());
        List<List<JoinStep>> found = new ArrayList<>();
        while (!queue.isEmpty()) {
            var path = queue.removeFirst();
            Integer current = path.isEmpty() ? base : path.get(path.size() - 1).toTableId();
            if (current.equals(target)) {
                found.add(path);
                if (found.size() == MAX_PATHS_PER_TARGET) {
                    budget.truncated |= !queue.isEmpty();
                    break;
                }
                continue;
            }
            for (JoinStep edge : graph.getOrDefault(current, List.of())) {
                if (!budget.expand()) return found;
                if (edge.toTableId().equals(base)
                        || path.stream()
                                .anyMatch(step -> step.toTableId().equals(edge.toTableId())))
                    continue;
                if (path.size() == MAX_HOPS) {
                    budget.truncated = true;
                    continue;
                }
                var next = new ArrayList<>(path);
                next.add(edge);
                queue.addLast(List.copyOf(next));
            }
        }
        return found;
    }

    private List<List<JoinStep>> combine(
            List<List<JoinStep>> plans,
            List<List<JoinStep>> paths,
            Integer target,
            Budget budget,
            Comparator<List<JoinStep>> order) {
        Map<String, List<JoinStep>> combined = new LinkedHashMap<>();
        plans.stream()
                .filter(plan -> covers(plan, target))
                .forEach(plan -> combined.put(key(plan), plan));
        int attempts = 0;
        for (var plan : plans) {
            if (covers(plan, target)) continue;
            for (var path : paths) {
                if (++attempts > MAX_COMBINATIONS) {
                    budget.truncated = true;
                    return combined.values().stream().sorted(order).toList();
                }
                merge(plan, path).ifPresent(result -> combined.putIfAbsent(key(result), result));
            }
        }
        return combined.values().stream().sorted(order).toList();
    }

    private boolean covers(List<JoinStep> plan, Integer target) {
        return plan.stream().anyMatch(step -> step.toTableId().equals(target));
    }

    private Optional<List<JoinStep>> merge(List<JoinStep> plan, List<JoinStep> path) {
        Map<Integer, JoinStep> parents = new HashMap<>();
        plan.forEach(step -> parents.put(step.toTableId(), step));
        List<JoinStep> merged = new ArrayList<>(plan);
        for (var step : path) {
            var existing = Optional.ofNullable(parents.get(step.toTableId()));
            if (existing.isPresent()) {
                if (!existing.get().equals(step)) return Optional.empty();
            } else {
                parents.put(step.toTableId(), step);
                merged.add(step);
            }
        }
        return Optional.of(List.copyOf(merged));
    }

    private String key(List<JoinStep> plan) {
        return plan.stream()
                .map(step -> step.relationId() + ":" + step.fromTableId())
                .sorted()
                .collect(Collectors.joining(","));
    }

    private static class Budget {
        private int expansions;
        private boolean truncated;

        boolean expand() {
            if (++expansions <= MAX_EXPANSIONS) return true;
            truncated = true;
            return false;
        }
    }
}
