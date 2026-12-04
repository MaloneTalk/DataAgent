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
package io.github.malonetalk.service;

import static io.github.malonetalk.service.MetricExpressionParser.invalid;
import static io.github.malonetalk.utils.SemanticUtils.normalizeIdentifier;

import io.github.malonetalk.entity.ColumnInfo;
import io.github.malonetalk.entity.TableInfo;
import io.github.malonetalk.enums.MetricDefinitionType;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.mapper.ColumnSemanticInfoMapper;
import io.github.malonetalk.mapper.MetricInfoMapper;
import io.github.malonetalk.mapper.TableInfoMapper;
import io.github.malonetalk.model.bo.DataPermissionScopeBo;
import io.github.malonetalk.model.bo.MetricChoiceBo;
import io.github.malonetalk.model.bo.MetricInfoBo;
import io.github.malonetalk.model.bo.MetricResolutionBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.converter.MetricConverter;
import io.github.malonetalk.model.holder.UserContextHolder;
import io.github.malonetalk.model.po.MetricInfoPo;
import io.github.malonetalk.model.vo.MetricDependencyGraphVo;
import io.github.malonetalk.model.vo.MetricDependencyGraphVo.Node;
import io.github.malonetalk.utils.JsonUtil;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MetricDefinitionService {
    private final MetricInfoMapper metrics;
    private final TableInfoMapper tables;
    private final ColumnSemanticInfoMapper columns;
    private final MetricConverter converter;
    private final JsonUtil json;
    private final DataPermissionService permissions;
    private final UserContextHolder users;

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public MetricResolutionBo resolveAuthorized(
            Integer datasourceId, String metricKey, UserContextBo user) {
        var resolution = resolver(snapshot(datasourceId, Optional.empty())).resolve(metricKey);
        requireReadable(resolution, permissions.loadScope(user, datasourceId));
        return resolution;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<MetricChoiceBo> availableChoices(
            Integer datasourceId, List<MetricInfoBo> candidates) {
        var snapshot = snapshot(datasourceId, Optional.empty());
        // Version the root definitions actually shown, even if an edit committed after lookup.
        var offeredIds = candidates.stream().map(MetricInfoBo::getId).collect(Collectors.toSet());
        snapshot.metrics().removeIf(metric -> offeredIds.contains(metric.getId()));
        candidates.stream().map(converter::toPo).forEach(snapshot.metrics()::add);
        List<MetricChoiceBo> choices = new ArrayList<>();
        for (var candidate : candidates) {
            try {
                var resolution = resolver(snapshot).resolve(candidate.getMetricKey());
                choices.add(
                        new MetricChoiceBo(
                                candidate.getId(),
                                candidate.getMetricKey(),
                                resolution.graph().definitionHash()));
            } catch (BusinessException exception) {
                // Keep invalid candidates out without rolling back the pending-choice update.
                if (exception.getErrorCode() != ErrorCode.BAD_REQUEST) throw exception;
            }
        }
        return choices;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public MetricDependencyGraphVo graph(Integer metricId) {
        MetricInfoPo metric =
                Optional.ofNullable(metrics.selectById(metricId))
                        .orElseThrow(() -> invalid("指标不存在: " + metricId));
        var snapshot = snapshot(metric.getDatasourceId(), Optional.empty());
        var resolution = resolver(snapshot).resolve(metric.getMetricKey());
        var scope = permissions.loadGrantedScope(users.checkAndGet(), metric.getDatasourceId());
        requireReadable(resolution, scope);
        var graph = resolution.graph();
        var directUsers =
                references(snapshot.metrics())
                        .getOrDefault(normalizeIdentifier(metric.getMetricKey()), Set.of());
        List<Node> usedBy =
                snapshot.metrics().stream()
                        .filter(
                                owner ->
                                        directUsers.contains(
                                                normalizeIdentifier(owner.getMetricKey())))
                        .filter(owner -> readable(owner, scope, snapshot))
                        .map(converter::toDependencyNode)
                        .distinct()
                        .toList();
        return graph.toBuilder().usedBy(usedBy).build();
    }

    /** Call while holding the datasource write lock, before committing definition changes. */
    public MetricResolutionBo validateMetric(MetricInfoPo candidate) {
        var snapshot = snapshot(candidate.getDatasourceId(), Optional.of(candidate));
        var resolution = resolver(snapshot).resolve(candidate.getMetricKey());
        if (resolution.tableName().isPresent()) {
            requireReadable(
                    resolution,
                    permissions.loadGrantedScope(users.checkAndGet(), candidate.getDatasourceId()));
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
            return false;
        }
    }

    private static void requireReadable(
            MetricResolutionBo resolution, DataPermissionScopeBo scope) {
        if (resolution.tableName().isEmpty()) {
            if (!scope.unrestricted()) {
                throw BusinessException.of(ErrorCode.FORBIDDEN, "指标未配置来源表，无法校验字段权限");
            }
            return;
        }
        if (!scope.canColumns(
                resolution.tableName().orElseThrow(), resolution.referencedColumns())) {
            throw BusinessException.of(ErrorCode.FORBIDDEN, "指标引用了未授权的表或字段");
        }
    }

    public void requireUnreferenced(MetricInfoPo metric) {
        if (!references(metrics.selectByDatasource(metric.getDatasourceId()))
                .getOrDefault(normalizeIdentifier(metric.getMetricKey()), Set.of())
                .isEmpty()) {
            throw invalid("该定义仍被指标引用，请先解除依赖后再删除");
        }
    }

    private void validateAffected(Snapshot snapshot, String key) {
        var references = references(snapshot.metrics());
        Set<String> affected = new HashSet<>();
        var pending = new ArrayDeque<>(references.getOrDefault(normalizeIdentifier(key), Set.of()));
        while (!pending.isEmpty()) {
            String owner = pending.removeFirst();
            if (affected.add(owner)) {
                pending.addAll(references.getOrDefault(owner, Set.of()));
            }
        }
        snapshot.metrics().stream()
                .filter(metric -> affected.contains(normalizeIdentifier(metric.getMetricKey())))
                .forEach(metric -> resolver(snapshot).resolve(metric.getMetricKey()));
    }

    private Map<String, Set<String>> references(List<MetricInfoPo> definitions) {
        Map<String, Set<String>> references = new LinkedHashMap<>();
        for (var metric : definitions) {
            if (metric.getDefinitionType() != MetricDefinitionType.FORMULA) continue;
            MetricExpressionParser.formula(
                    metric.getMeasureExpr(),
                    column ->
                            references
                                    .computeIfAbsent(
                                            normalizeIdentifier(column.getColumnName()),
                                            ignored -> new HashSet<>())
                                    .add(normalizeIdentifier(metric.getMetricKey())));
        }
        return references;
    }

    private Snapshot snapshot(Integer datasourceId, Optional<MetricInfoPo> metricOverride) {
        // ponytail: datasource snapshots keep graph validation simple; index/cache only if measured
        // necessary.
        var metricRows = new ArrayList<>(metrics.selectByDatasource(datasourceId));
        metricOverride.ifPresent(
                candidate -> {
                    metricRows.removeIf(
                            row ->
                                    Objects.equals(row.getId(), candidate.getId())
                                            || row.getMetricKey()
                                                    .equalsIgnoreCase(candidate.getMetricKey()));
                    metricRows.add(candidate);
                });
        return new Snapshot(
                metricRows,
                tables.selectByDatasourceId(datasourceId),
                columns.selectByDatasourceId(datasourceId));
    }

    private MetricDefinitionResolver resolver(Snapshot snapshot) {
        return new MetricDefinitionResolver(
                snapshot.metrics(), snapshot.tables(), snapshot.columns(), converter, json);
    }

    private record Snapshot(
            List<MetricInfoPo> metrics, List<TableInfo> tables, List<ColumnInfo> columns) {}
}
