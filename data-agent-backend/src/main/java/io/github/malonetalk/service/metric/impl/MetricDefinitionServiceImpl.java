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
package io.github.malonetalk.service.metric.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.github.malonetalk.enums.MetricDefinitionType;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.helper.metric.MetricExpressionHelper;
import io.github.malonetalk.helper.semantic.SemanticAvailabilityHelper;
import io.github.malonetalk.mapper.MetricInfoMapper;
import io.github.malonetalk.mapper.TableInfoMapper;
import io.github.malonetalk.model.bo.DataPermissionScopeBo;
import io.github.malonetalk.model.bo.MetricChoiceBo;
import io.github.malonetalk.model.bo.MetricDependencyGraphBo;
import io.github.malonetalk.model.bo.MetricDependencyGraphBo.Node;
import io.github.malonetalk.model.bo.MetricInfoBo;
import io.github.malonetalk.model.bo.MetricResolutionBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.converter.MetricConverter;
import io.github.malonetalk.model.po.ColumnInfo;
import io.github.malonetalk.model.po.MetricInfoPo;
import io.github.malonetalk.model.po.TableInfo;
import io.github.malonetalk.service.metric.MetricDefinitionService;
import io.github.malonetalk.service.permission.DataPermissionService;
import io.github.malonetalk.service.semantic.SemanticMetadataQueryService;
import io.github.malonetalk.utils.JsonUtils;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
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
    private final JsonUtils json;
    private final DataPermissionService permissions;

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    @Override
    public MetricResolutionBo resolveAuthorized(
            Integer datasourceId, String metricKey, UserContextBo user) {
        var resolution =
                resolver(dependencySnapshot(datasourceId, List.of(metricKey))).resolve(metricKey);
        requireReadable(resolution, permissions.loadScope(user, datasourceId));
        return resolution;
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public MetricResolutionBo.Batch resolveAuthorizedBatch(
            Integer datasourceId, List<String> metricKeys, DataPermissionScopeBo scope) {
        var snapshot = dependencySnapshot(datasourceId, metricKeys);
        List<MetricResolutionBo> results = new ArrayList<>();
        for (String key : metricKeys) {
            var resolution = resolver(snapshot).resolve(key);
            requireReadable(resolution, scope);
            results.add(resolution);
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
    public List<MetricInfoBo> readableMetrics(
            Integer datasourceId, List<String> metricKeys, UserContextBo user) {
        if (metricKeys.isEmpty()) return List.of();
        var scope = permissions.loadScope(user, datasourceId);
        var snapshot = dependencySnapshot(datasourceId, metricKeys);
        List<MetricInfoBo> visible = new ArrayList<>();
        for (String key : metricKeys) {
            try {
                resolver(snapshot).readableMetric(key, scope).ifPresent(visible::add);
            } catch (BusinessException exception) {
                // 失效的定义不阻断同页其他指标，存储故障等非口径错误仍交给工具出口。
                if (exception.getErrorCode() != ErrorCode.BAD_REQUEST
                        && exception.getErrorCode() != ErrorCode.FORBIDDEN) throw exception;
            }
        }
        return visible;
    }

    /** Pairs versioned choices with current definitions in the requested key order. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    @Override
    public Map<MetricChoiceBo, MetricInfoBo> availableChoices(
            Integer datasourceId, List<String> metricKeys, UserContextBo user) {
        var snapshot = dependencySnapshot(datasourceId, metricKeys);
        var scope = permissions.loadScope(user, datasourceId);
        Map<MetricChoiceBo, MetricInfoBo> choices = new LinkedHashMap<>();
        for (String metricKey : metricKeys) {
            try {
                var resolver = resolver(snapshot);
                var resolution = resolver.resolve(metricKey);
                requireReadable(resolution, scope);
                var root = resolution.metrics().get(0);
                choices.put(
                        new MetricChoiceBo(
                                root.getId(), root.getMetricKey(), resolver.definitionHash()),
                        root);
            } catch (BusinessException exception) {
                // Keep unavailable candidates out without rolling back the pending-choice update.
                if (exception.getErrorCode() != ErrorCode.BAD_REQUEST
                        && exception.getErrorCode() != ErrorCode.FORBIDDEN) throw exception;
            }
        }
        return choices;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    @Override
    public MetricDependencyGraphBo graph(Integer metricId, UserContextBo user) {
        MetricInfoPo metric =
                Optional.ofNullable(metrics.selectById(metricId))
                        .orElseThrow(
                                () ->
                                        BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                                                .message("指标不存在: " + metricId)
                                                .toException());
        var snapshot = snapshot(metric.getDatasourceId(), Optional.empty());
        var resolver = resolver(snapshot, true);
        var resolution = resolver.resolve(metric.getMetricKey());
        var scope = permissions.loadGrantedScope(user, metric.getDatasourceId());
        requireReadable(resolution, scope);
        var directUsers =
                references(snapshot.metrics()).getOrDefault(metric.getMetricKey(), Set.of());
        List<Node> usedBy =
                snapshot.metrics().stream()
                        .filter(owner -> directUsers.contains(owner.getMetricKey()))
                        .filter(owner -> readable(owner, scope, snapshot))
                        .map(converter::toDependencyNode)
                        .toList();
        return resolver.graph(metric, usedBy);
    }

    /** Call while holding the datasource write lock, before committing definition changes. */
    @Override
    public MetricResolutionBo validateMetric(MetricInfoPo candidate, UserContextBo user) {
        var snapshot = snapshot(candidate.getDatasourceId(), Optional.of(candidate));
        var resolution = resolver(snapshot).resolve(candidate.getMetricKey());
        if (resolution.tableName().isPresent()) {
            requireReadable(
                    resolution, permissions.loadGrantedScope(user, candidate.getDatasourceId()));
        }
        Optional.ofNullable(candidate.getId())
                .ifPresent(ignored -> validateAffected(snapshot, candidate.getMetricKey()));
        return resolution;
    }

    private boolean readable(MetricInfoPo metric, DataPermissionScopeBo scope, Snapshot snapshot) {
        try {
            requireReadable(resolver(snapshot).resolve(metric.getMetricKey()), scope);
            return true;
        } catch (BusinessException exception) {
            if (exception.getErrorCode() != ErrorCode.BAD_REQUEST
                    && exception.getErrorCode() != ErrorCode.FORBIDDEN) throw exception;
            return false;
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
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("该定义仍被指标引用，请先解除依赖后再删除")
                    .toException();
        }
    }

    private void validateAffected(Snapshot snapshot, String key) {
        var references = references(snapshot.metrics());
        Set<String> affected = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        var pending = new ArrayDeque<>(references.getOrDefault(key, Set.of()));
        while (!pending.isEmpty()) {
            String owner = pending.removeFirst();
            if (affected.add(owner)) {
                pending.addAll(references.getOrDefault(owner, Set.of()));
            }
        }
        snapshot.metrics().stream()
                .filter(metric -> affected.contains(metric.getMetricKey()))
                .forEach(metric -> resolver(snapshot).resolve(metric.getMetricKey()));
    }

    private Map<String, Set<String>> references(List<MetricInfoPo> definitions) {
        Map<String, Set<String>> references = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (var metric : definitions) {
            if (metric.getDefinitionType() != MetricDefinitionType.FORMULA) continue;
            MetricExpressionHelper.formula(
                    metric.getMeasureExpr(),
                    column ->
                            references
                                    .computeIfAbsent(
                                            column.getUnquotedColumnName(),
                                            ignored -> new TreeSet<>(String.CASE_INSENSITIVE_ORDER))
                                    .add(metric.getMetricKey()));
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
                throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                        .message("指标依赖超过允许的节点数")
                        .toException();
            var batch =
                    metrics.selectList(
                            Wrappers.<MetricInfoPo>lambdaQuery()
                                    .eq(MetricInfoPo::getDatasourceId, datasourceId)
                                    .in(MetricInfoPo::getMetricKey, pending));
            rows.addAll(batch);
            seen.addAll(pending);
            pending.clear();
            for (var row : batch) {
                if (row.getDefinitionType() != MetricDefinitionType.FORMULA) continue;
                try {
                    MetricExpressionHelper.formula(
                            row.getMeasureExpr(),
                            column -> {
                                String key = column.getUnquotedColumnName();
                                if (!seen.contains(key)) pending.add(key);
                            });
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
        // ponytail: datasource snapshots keep graph validation simple; index/cache only if measured
        // necessary.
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
        return resolver(snapshot, false);
    }

    private MetricDefinitionResolver resolver(Snapshot snapshot, boolean collectGraph) {
        return new MetricDefinitionResolver(
                snapshot.metrics(),
                snapshot.tables(),
                snapshot.columns(),
                converter,
                json,
                collectGraph);
    }

    private record Snapshot(
            List<MetricInfoPo> metrics, List<TableInfo> tables, List<ColumnInfo> columns) {}
}
