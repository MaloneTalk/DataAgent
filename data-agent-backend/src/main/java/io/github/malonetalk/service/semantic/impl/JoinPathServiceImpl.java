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
package io.github.malonetalk.service.semantic.impl;

import static io.github.malonetalk.utils.SemanticUtils.normalizeIdentifier;

import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.helper.semantic.JoinRelationHelper;
import io.github.malonetalk.helper.semantic.SemanticAvailabilityHelper;
import io.github.malonetalk.mapper.LogicalTableRelationMapper;
import io.github.malonetalk.model.bo.DataPermissionScopeBo;
import io.github.malonetalk.model.bo.JoinPathPresentationBo;
import io.github.malonetalk.model.bo.JoinPathResultBo;
import io.github.malonetalk.model.bo.JoinPathResultBo.JoinPolicyStatus;
import io.github.malonetalk.model.bo.JoinPathResultBo.JoinStep;
import io.github.malonetalk.model.converter.JoinPathConverter;
import io.github.malonetalk.model.po.ColumnInfo;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.model.po.TableInfo;
import io.github.malonetalk.service.datasource.TableAvailabilityService;
import io.github.malonetalk.service.semantic.JoinPathService;
import io.github.malonetalk.service.semantic.SemanticMetadataQueryService;
import io.github.malonetalk.utils.RequestAssertUtils;
import java.util.ArrayList;
import java.util.HashMap;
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
public class JoinPathServiceImpl implements JoinPathService {
    private final SemanticMetadataQueryService semanticMetadata;
    private static final int MAX_TARGETS = 5;

    private final LogicalTableRelationMapper relations;
    private final TableAvailabilityService csvAccess;
    private final JoinRelationHelper policy;
    private final JoinPathConverter converter;

    @Override
    public JoinPathResultBo findPaths(
            DatasourcePo datasource,
            String baseTable,
            List<String> targetTables,
            DataPermissionScopeBo scope) {
        return search(datasource, baseTable, targetTables, scope, List.of()).plans();
    }

    @Override
    public JoinPathResultBo.Resolved resolveUnique(
            DatasourcePo datasource,
            String baseTable,
            List<String> targetTables,
            DataPermissionScopeBo scope,
            List<ColumnInfo> baseColumns) {
        var search = search(datasource, baseTable, targetTables, scope, baseColumns);
        var allowed =
                search.plans().candidates().stream()
                        .filter(c -> c.joinPolicyStatus() == JoinPolicyStatus.ALLOWED)
                        .toList();
        // 截断的候选不能证明路径唯一，避免自动选错业务关系。
        if (search.plans().truncated() || allowed.size() != 1)
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("无法确定唯一可用的关联路径，请检查维度和表关系")
                    .toException();
        var joins = allowed.get(0).joins();
        var joinedIds = joins.stream().map(JoinStep::toTableId).collect(Collectors.toSet());
        var columns = new ArrayList<>(baseColumns);
        search.columns().stream()
                .filter(c -> joinedIds.contains(c.getTableId()))
                .filter(SemanticAvailabilityHelper::isColumnAvailable)
                .filter(c -> scope.canColumn(c.getTableName(), c.getColumnName()))
                .forEach(columns::add);
        return new JoinPathResultBo.Resolved(joins, List.copyOf(columns));
    }

    private record Search(JoinPathResultBo plans, List<ColumnInfo> columns) {}

    private Search search(
            DatasourcePo datasource,
            String baseTable,
            List<String> targetTables,
            DataPermissionScopeBo scope,
            List<ColumnInfo> baseColumns) {
        String baseName = authorizeName(baseTable, scope);
        var targetNames = authorizeTargets(targetTables, scope);
        var available = availableTables(datasource, scope);
        var byName =
                available.values().stream()
                        .collect(
                                Collectors.toMap(
                                        table -> normalizeIdentifier(table.getTableName()),
                                        table -> table));
        TableInfo base = requireAvailable(baseName, byName);
        Set<Integer> targets = requireTargets(base, targetNames, byName);
        List<ColumnInfo> metadata;
        if (baseColumns.isEmpty()) {
            metadata = semanticMetadata.columns(datasource.getId());
        } else {
            // 起点不会再作为目标表。其余表的完整主键必须在权限裁剪前检查。
            var remaining = new LinkedHashSet<>(available.keySet());
            remaining.remove(base.getId());
            metadata = new ArrayList<>(baseColumns);
            metadata.addAll(semanticMetadata.columnsByTableIds(datasource.getId(), remaining));
        }
        var visibleColumns = visibleColumns(metadata, available, scope);
        var graph = buildGraph(datasource.getId(), available, visibleColumns);
        // 主键完整性必须使用权限裁剪前的元数据；按目标表分组，避免每条边重扫全部列。
        var primaryKeys =
                metadata.stream()
                        .filter(c -> Boolean.TRUE.equals(c.getPrimaryKey()))
                        .collect(Collectors.groupingBy(ColumnInfo::getTableId));
        Map<JoinStep, List<String>> problems =
                graph.values().stream()
                        .flatMap(List::stream)
                        .distinct()
                        .collect(
                                Collectors.toMap(
                                        step -> step,
                                        step ->
                                                policy.problems(
                                                        step,
                                                        primaryKeys.getOrDefault(
                                                                step.toTableId(), List.of()))));
        Set<JoinStep> allowed =
                graph.values().stream()
                        .flatMap(List::stream)
                        .filter(step -> problems.get(step).isEmpty())
                        .collect(Collectors.toSet());
        var plans =
                converter.toResult(
                        JoinPathPresentationBo.builder()
                                .base(base)
                                .targets(targets)
                                .tables(available)
                                .problems(problems)
                                .result(
                                        JoinPathSearch.search(
                                                base.getId(), targets, graph, allowed))
                                .maxHops(MAX_HOPS)
                                .build());
        return new Search(plans, metadata);
    }

    private List<String> authorizeTargets(List<String> targetTables, DataPermissionScopeBo scope) {
        RequestAssertUtils.requireNotEmpty(targetTables, "target_tables cannot be empty.");
        if (targetTables.size() > MAX_TARGETS) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("At most 5 target tables are supported.")
                    .toException();
        }
        return targetTables.stream().map(name -> authorizeName(name, scope)).distinct().toList();
    }

    private Set<Integer> requireTargets(
            TableInfo base, List<String> targetNames, Map<String, TableInfo> available) {
        Set<Integer> targets =
                targetNames.stream()
                        .map(name -> requireAvailable(name, available).getId())
                        .collect(Collectors.toCollection(LinkedHashSet::new));
        targets.remove(base.getId());
        if (targets.isEmpty()) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("Include at least one target different from the base table.")
                    .toException();
        }
        return targets;
    }

    /** 先按权限及发布状态收窄节点，路径搜索不能通过中间表绕过访问控制。 */
    private Map<Integer, TableInfo> availableTables(
            DatasourcePo datasource, DataPermissionScopeBo scope) {
        var ready = csvAccess.readyFilter(datasource);
        return semanticMetadata.tables(datasource.getId()).stream()
                .filter(SemanticAvailabilityHelper::isTableAvailable)
                .filter(
                        table ->
                                scope.canTable(table.getTableName())
                                        && ready.test(table.getTableName()))
                .collect(Collectors.toMap(TableInfo::getId, table -> table));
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
                        RequestAssertUtils.requireNotBlank(name, "Table name cannot be blank.")));
    }

    private TableInfo requireAvailable(String name, Map<String, TableInfo> available) {
        return Optional.ofNullable(available.get(name))
                .orElseThrow(
                        () ->
                                BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                                        .message(
                                                "Requested table is unavailable. Synchronize schema"
                                                        + " and check visibility.")
                                        .toException());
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
}
