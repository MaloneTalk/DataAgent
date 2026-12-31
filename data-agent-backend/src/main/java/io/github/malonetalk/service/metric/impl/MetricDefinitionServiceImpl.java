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
package io.github.malonetalk.service.metric.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.github.malonetalk.enums.ColumnSemanticType;
import io.github.malonetalk.enums.MetricDefinitionType;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.helper.metric.MetricDefinitionResolver;
import io.github.malonetalk.helper.metric.MetricExpressionHelper;
import io.github.malonetalk.helper.semantic.SemanticAvailabilityHelper;
import io.github.malonetalk.mapper.MetricInfoMapper;
import io.github.malonetalk.mapper.TableInfoMapper;
import io.github.malonetalk.model.bo.DataPermissionScopeBo;
import io.github.malonetalk.model.bo.MetricDependencyGraphBo;
import io.github.malonetalk.model.bo.MetricDependencyGraphBo.Node;
import io.github.malonetalk.model.bo.MetricResolutionBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.converter.MetricChoiceConverter;
import io.github.malonetalk.model.converter.MetricConverter;
import io.github.malonetalk.model.po.ColumnInfo;
import io.github.malonetalk.model.po.MetricInfoPo;
import io.github.malonetalk.model.po.TableInfo;
import io.github.malonetalk.service.metric.MetricDefinitionService;
import io.github.malonetalk.service.permission.DataPermissionService;
import io.github.malonetalk.service.semantic.SemanticMetadataQueryService;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MetricDefinitionServiceImpl implements MetricDefinitionService {
    private final SemanticMetadataQueryService semanticMetadata;
    private final MetricInfoMapper metrics;
    private final TableInfoMapper tableMapper;
    private final MetricConverter converter;
    private final MetricChoiceConverter choices;
    private final DataPermissionService permissions;

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    @Override
    public Optional<MetricResolutionBo> findAuthorized(
            Integer datasourceId,
            String metricKey,
            DataPermissionScopeBo scope,
            boolean includeDimensions) {
        // 首批依赖查询已读取根指标，在同一快照内区分未命中和重复 key。
        var snapshot = dependencySnapshot(datasourceId, List.of(metricKey));
        long count =
                snapshot.metrics().stream()
                        .filter(row -> row.getMetricKey().equalsIgnoreCase(metricKey))
                        .count();
        if (count == 0) return Optional.empty();
        if (count > 1)
            throw BusinessErrorBuilder.forType(ErrorType.METRIC_KEY_DUPLICATE)
                    .message("同一数据源存在重复的有效指标 key: " + metricKey)
                    .toException();
        var resolved = resolveForRead(() -> resolver(snapshot).resolve(metricKey), scope);
        return Optional.of(
                includeDimensions
                        ? withDimensions(resolved, dimensions(snapshot, scope))
                        : resolved);
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public MetricResolutionBo.Batch resolveAuthorizedBatch(
            Integer datasourceId, List<String> metricKeys, DataPermissionScopeBo scope) {
        var snapshot = dependencySnapshot(datasourceId, metricKeys);
        var resolver = resolver(snapshot);
        List<MetricResolutionBo> results = new ArrayList<>();
        for (String key : metricKeys) {
            results.add(resolveForRead(() -> resolver.resolve(key), scope));
        }
        var columns =
                snapshot.columns().stream()
                        .filter(SemanticAvailabilityHelper::hasPhysicalColumn)
                        .filter(c -> scope.canColumn(c.getTableName(), c.getColumnName()))
                        .toList();
        return new MetricResolutionBo.Batch(List.copyOf(results), columns);
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<MetricResolutionBo> readableDefinitions(
            Integer datasourceId,
            List<String> metricKeys,
            DataPermissionScopeBo scope,
            boolean includeDimensions) {
        if (metricKeys.isEmpty()) return List.of();
        var snapshot = dependencySnapshot(datasourceId, metricKeys);
        var resolver = resolver(snapshot);
        var readable =
                metricKeys.stream()
                        .flatMap(key -> readable(key, scope, resolver).stream())
                        .filter(r -> r.tableName().isPresent());
        // 目录、候选版本校验和历史证据均不展示维度，跳过列分组及结果复制。
        if (!includeDimensions) return readable.toList();
        var dimensions = dimensions(snapshot, scope);
        return readable.map(r -> withDimensions(r, dimensions)).toList();
    }

    private MetricResolutionBo withDimensions(
            MetricResolutionBo resolved, Map<String, List<ColumnInfo>> dimensions) {
        return resolved.withDimensions(
                resolved.tableName().map(dimensions::get).orElseGet(List::of));
    }

    /** 复用本批解析的表列快照。指标可读不代表用户有权发现来源表上的其他维度。 */
    private Map<String, List<ColumnInfo>> dimensions(
            Snapshot snapshot, DataPermissionScopeBo scope) {
        var tables =
                snapshot.tables().stream()
                        .filter(SemanticAvailabilityHelper::isTableAvailable)
                        .map(TableInfo::getId)
                        .collect(Collectors.toSet());
        return snapshot.columns().stream()
                .filter(c -> tables.contains(c.getTableId()))
                .filter(SemanticAvailabilityHelper::isColumnAvailable)
                .filter(
                        c ->
                                c.getSemanticType() == ColumnSemanticType.DIMENSION
                                        || c.getSemanticType() == ColumnSemanticType.LOCATION
                                        || c.getSemanticType() == ColumnSemanticType.TIME)
                .filter(c -> scope.canColumn(c.getTableName(), c.getColumnName()))
                .collect(
                        Collectors.groupingBy(
                                ColumnInfo::getTableName, Collectors.toUnmodifiableList()));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    @Override
    public MetricDependencyGraphBo graph(Integer metricId, UserContextBo user) {
        MetricInfoPo metric =
                Optional.ofNullable(metrics.selectById(metricId))
                        .orElseThrow(
                                () ->
                                        BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                                                .message("指标不存在: " + metricId)
                                                .toException());
        var snapshot = snapshot(metric.getDatasourceId(), Optional.empty());
        var resolver = resolver(snapshot);
        var graph = new MetricDefinitionResolver.Graph();
        var scope = permissions.loadGrantedScope(user, metric.getDatasourceId());
        var resolution =
                resolveForRead(
                        () -> resolver.resolve(metric.getMetricKey(), Optional.of(graph)), scope);
        var directUsers =
                references(snapshot.metrics()).getOrDefault(metric.getMetricKey(), Set.of());
        List<Node> usedBy =
                snapshot.metrics().stream()
                        .filter(owner -> directUsers.contains(owner.getMetricKey()))
                        .filter(
                                owner ->
                                        readable(owner.getMetricKey(), scope, resolver).isPresent())
                        .map(converter::toDependencyNode)
                        .toList();
        return graph.build(metric, usedBy, choices.definitionHash(resolution));
    }

    /** Call while holding the datasource write lock, before committing definition changes. */
    @Override
    public MetricResolutionBo validateMetric(MetricInfoPo candidate, UserContextBo user) {
        var snapshot = snapshot(candidate.getDatasourceId(), Optional.of(candidate));
        var resolver = resolver(snapshot);
        var resolution = resolver.resolve(candidate.getMetricKey());
        if (resolution.tableName().isPresent()) {
            requireReadable(
                    resolution, permissions.loadGrantedScope(user, candidate.getDatasourceId()));
        }
        if (candidate.getId() != null)
            validateAffected(snapshot.metrics(), candidate.getMetricKey(), resolver);
        return resolution;
    }

    /** 候选和反向引用跳过失效或不可读的定义，其他异常仍交给统一出口。 */
    private Optional<MetricResolutionBo> readable(
            String key, DataPermissionScopeBo scope, MetricDefinitionResolver resolver) {
        try {
            return Optional.of(resolveForRead(() -> resolver.resolve(key), scope));
        } catch (BusinessException exception) {
            if (exception.getErrorCode() != ErrorCode.BAD_REQUEST
                    && exception.getErrorCode() != ErrorCode.FORBIDDEN) throw exception;
            return Optional.empty();
        }
    }

    /** 授权依赖解析出的列集合，解析失败前无法证明调用者可见，受限用户只能获得统一提示。 */
    private static MetricResolutionBo resolveForRead(
            Supplier<MetricResolutionBo> resolve, DataPermissionScopeBo scope) {
        try {
            var resolution = resolve.get();
            requireReadable(resolution, scope);
            return resolution;
        } catch (BusinessException exception) {
            if (scope.unrestricted() || exception.getErrorCode() != ErrorCode.BAD_REQUEST)
                throw exception;
            throw BusinessErrorBuilder.forType(ErrorType.FORBIDDEN)
                    .message("指标不可用或无权访问")
                    .cause(exception)
                    .toException();
        }
    }

    private static void requireReadable(
            MetricResolutionBo resolution, DataPermissionScopeBo scope) {
        if (resolution.tableName().isEmpty()) {
            if (!scope.unrestricted()) {
                throw BusinessErrorBuilder.forType(ErrorType.FORBIDDEN)
                        .message("指标未配置来源表，无法校验字段权限")
                        .toException();
            }
            return;
        }
        if (!scope.canColumns(
                resolution.tableName().orElseThrow(), resolution.referencedColumns())) {
            throw BusinessErrorBuilder.forType(ErrorType.FORBIDDEN)
                    .message("指标引用了未授权的表或字段")
                    .toException();
        }
    }

    @Override
    public void requireUnreferenced(MetricInfoPo metric) {
        if (!references(metrics.selectByDatasource(metric.getDatasourceId()))
                .getOrDefault(metric.getMetricKey(), Set.of())
                .isEmpty()) {
            throw BusinessErrorBuilder.forType(ErrorType.METRIC_DEFINITION_REFERENCED)
                    .message("该定义仍被指标引用，请先解除依赖后再删除")
                    .toException();
        }
    }

    private void validateAffected(
            List<MetricInfoPo> definitions, String key, MetricDefinitionResolver resolver) {
        var references = references(definitions);
        Set<String> affected = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        var pending = new ArrayDeque<>(references.getOrDefault(key, Set.of()));
        while (!pending.isEmpty()) {
            String owner = pending.removeFirst();
            if (affected.add(owner)) {
                resolver.resolve(owner);
                pending.addAll(references.getOrDefault(owner, Set.of()));
            }
        }
    }

    private Map<String, Set<String>> references(List<MetricInfoPo> definitions) {
        Map<String, Set<String>> references = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (var metric : definitions) {
            if (metric.getDefinitionType() != MetricDefinitionType.FORMULA) continue;
            for (String key : MetricExpressionHelper.dependencies(metric.getMeasureExpr())) {
                references
                        .computeIfAbsent(
                                key, ignored -> new TreeSet<>(String.CASE_INSENSITIVE_ORDER))
                        .add(metric.getMetricKey());
            }
        }
        return references;
    }

    /** 只读查询按依赖层批量加载；修改、反向引用和完整依赖图仍需全量快照。 */
    private Snapshot dependencySnapshot(Integer datasourceId, List<String> roots) {
        Set<String> seen = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        Set<String> pending = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        pending.addAll(roots);
        List<MetricInfoPo> rows = new ArrayList<>();
        for (int depth = 0;
                !pending.isEmpty() && depth < MetricDefinitionResolver.MAX_DEPTH;
                depth++) {
            if (seen.size() + pending.size() > roots.size() * MetricDefinitionResolver.MAX_METRICS)
                throw BusinessErrorBuilder.forType(ErrorType.METRIC_DEPENDENCY_LIMIT_EXCEEDED)
                        .message("指标依赖超过允许的节点数")
                        .toException();
            var batch =
                    metrics.selectList(
                            Wrappers.<MetricInfoPo>lambdaQuery()
                                    .eq(MetricInfoPo::getDatasourceId, datasourceId)
                                    .in(MetricInfoPo::getMetricKey, pending));
            var current = pending;
            seen.addAll(current);
            pending = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
            for (var row : batch) {
                // 数据库排序规则可能匹配更多相似 key，按解析器的比较规则只接收本层依赖。
                if (!current.contains(row.getMetricKey())) continue;
                rows.add(row);
                if (row.getDefinitionType() != MetricDefinitionType.FORMULA) continue;
                try {
                    for (String key : MetricExpressionHelper.dependencies(row.getMeasureExpr())) {
                        if (!seen.contains(key)) pending.add(key);
                    }
                } catch (BusinessException exception) {
                    // 加载阶段只收集依赖。解析器逐个验证根指标，目录跳过坏口径，执行则整批拒绝。
                    if (exception.getErrorCode() != ErrorCode.BAD_REQUEST) throw exception;
                }
            }
        }
        var ids =
                rows.stream()
                        .map(MetricInfoPo::getSourceTableId)
                        .filter(Objects::nonNull)
                        .collect(Collectors.toSet());
        if (ids.isEmpty()) return new Snapshot(rows, List.of(), List.of());
        var tables =
                tableMapper.selectList(
                        Wrappers.<TableInfo>lambdaQuery()
                                .eq(TableInfo::getDatasourceId, datasourceId)
                                .in(TableInfo::getId, ids));
        return new Snapshot(rows, tables, semanticMetadata.columnsByTableIds(datasourceId, ids));
    }

    private Snapshot snapshot(Integer datasourceId, Optional<MetricInfoPo> metricOverride) {
        var metricRows = new ArrayList<>(metrics.selectByDatasource(datasourceId));
        metricOverride.ifPresent(
                candidate -> {
                    metricRows.removeIf(row -> Objects.equals(row.getId(), candidate.getId()));
                    metricRows.add(candidate);
                });
        return new Snapshot(
                metricRows,
                semanticMetadata.tables(datasourceId),
                semanticMetadata.columns(datasourceId));
    }

    private MetricDefinitionResolver resolver(Snapshot snapshot) {
        return new MetricDefinitionResolver(
                snapshot.metrics(), snapshot.tables(), snapshot.columns(), converter);
    }

    private record Snapshot(
            List<MetricInfoPo> metrics, List<TableInfo> tables, List<ColumnInfo> columns) {}
}
