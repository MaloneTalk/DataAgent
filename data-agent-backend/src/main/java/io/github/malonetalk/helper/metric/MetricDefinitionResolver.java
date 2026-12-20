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
package io.github.malonetalk.helper.metric;

import static io.github.malonetalk.helper.sql.SqlExpressionHelper.hasDatabaseQualifier;
import static io.github.malonetalk.utils.SemanticUtils.normalizeIdentifier;
import static org.springframework.util.StringUtils.hasText;

import io.github.malonetalk.enums.MetricDefinitionType;
import io.github.malonetalk.enums.MetricValueType;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.helper.sql.SqlExpressionHelper;
import io.github.malonetalk.model.bo.MetricDependencyGraphBo;
import io.github.malonetalk.model.bo.MetricDependencyGraphBo.Edge;
import io.github.malonetalk.model.bo.MetricDependencyGraphBo.Node;
import io.github.malonetalk.model.bo.MetricInfoBo;
import io.github.malonetalk.model.bo.MetricResolutionBo;
import io.github.malonetalk.model.converter.MetricConverter;
import io.github.malonetalk.model.po.ColumnInfo;
import io.github.malonetalk.model.po.MetricInfoPo;
import io.github.malonetalk.model.po.TableInfo;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.statement.select.AllColumns;

/** Resolves one immutable datasource snapshot; all mutable state belongs to this call. */
public final class MetricDefinitionResolver {
    public static final int MAX_DEPTH = 32;
    public static final int MAX_METRICS = 128;
    private final Map<String, List<MetricInfoPo>> definitions;
    private final Map<Integer, TableInfo> tables;
    private final Map<Integer, Map<String, ColumnInfo>> columns;
    private final MetricConverter converter;

    /** 同批根指标复用索引，保留重复 key 供逐项冲突校验。 */
    public MetricDefinitionResolver(
            List<MetricInfoPo> metrics,
            List<TableInfo> tables,
            List<ColumnInfo> columns,
            MetricConverter converter) {
        this.definitions =
                metrics.stream()
                        .collect(
                                Collectors.groupingBy(
                                        MetricInfoPo::getMetricKey,
                                        () -> new TreeMap<>(String.CASE_INSENSITIVE_ORDER),
                                        Collectors.toList()));
        this.tables = tables.stream().collect(Collectors.toMap(TableInfo::getId, t -> t));
        // 同一批依赖共用物理元数据索引，主键和规范列名匹配规则与字段校验一致。
        this.columns =
                columns.stream()
                        .collect(
                                Collectors.groupingBy(
                                        ColumnInfo::getTableId,
                                        Collectors.toMap(
                                                c -> normalizeIdentifier(c.getColumnName()),
                                                c -> c,
                                                (first, ignored) -> first)));
        this.converter = converter;
    }

    public MetricResolutionBo resolve(String key) {
        return resolve(key, Optional.empty());
    }

    public MetricResolutionBo resolve(String key, Optional<Graph> graph) {
        return new Traversal(graph).resolve(key);
    }

    /** 只在依赖拆解时收集，调用方验证来源授权后再生成图。 */
    public static final class Graph {
        private final Map<String, Node> nodes = new LinkedHashMap<>();
        private final Set<Edge> edges = new LinkedHashSet<>();

        public MetricDependencyGraphBo build(
                MetricInfoPo root, List<Node> usedBy, String definitionHash) {
            return MetricDependencyGraphBo.builder()
                    .rootId(metricId(root))
                    .nodes(List.copyOf(nodes.values()))
                    .edges(List.copyOf(edges))
                    .usedBy(usedBy)
                    .definitionHash(definitionHash)
                    .build();
        }
    }

    /** 根指标之间不能共享访问栈、已解析字段或币种校验状态。 */
    @RequiredArgsConstructor
    private final class Traversal {
        private final Optional<Graph> graph;
        private final Map<String, MetricInfoBo> metrics = new LinkedHashMap<>();
        private final Set<TableInfo> sources = new LinkedHashSet<>();
        private final Set<String> referencedColumns = new LinkedHashSet<>();
        private final Set<String> visiting = new LinkedHashSet<>();

        MetricResolutionBo resolve(String key) {
            metric(findMetric(key));
            requireCompatibleSources();
            return MetricResolutionBo.builder()
                    .metrics(List.copyOf(metrics.values()))
                    .tableName(sources.stream().findFirst().map(TableInfo::getTableName))
                    .referencedColumns(Set.copyOf(referencedColumns))
                    .build();
        }

        /** 依赖闭包只能在同一物理来源及币种下组合，先校验再生成对外定义快照。 */
        private void requireCompatibleSources() {
            if (sources.size() > 1)
                throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                        .message("派生指标依赖必须使用同一来源表")
                        .toException();
            if (metrics.values().stream()
                            .filter(value -> value.getValueType() == MetricValueType.MONEY)
                            .map(MetricInfoBo::getCurrencyCode)
                            .filter(Objects::nonNull)
                            .distinct()
                            .count()
                    > 1)
                throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                        .message("派生指标不允许混合不同币种")
                        .toException();
        }

        private void metric(MetricInfoPo metric) {
            String key = metric.getMetricKey();
            if (visiting.contains(key))
                throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                        .message("指标存在循环依赖: " + String.join(" → ", visiting) + " → " + key)
                        .toException();
            if (metrics.containsKey(key)) return;
            if (visiting.size() >= MAX_DEPTH || metrics.size() >= MAX_METRICS)
                throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                        .message("指标依赖超过允许的深度或节点数")
                        .toException();
            visiting.add(key);
            metrics.put(key, converter.toBo(metric));
            graph.ifPresent(g -> g.nodes.put(metricId(metric), converter.toDependencyNode(metric)));
            if (metric.getDefinitionType() == MetricDefinitionType.FORMULA) formula(metric);
            else sql(metric);
            visiting.remove(key);
        }

        private void formula(MetricInfoPo parent) {
            if (Optional.ofNullable(parent.getResultMultiplier())
                            .orElse(BigDecimal.ONE)
                            .compareTo(BigDecimal.ONE)
                    != 0)
                throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                        .message("派生指标结果倍率必须为1")
                        .toException();
            Set<String> dependencies = new LinkedHashSet<>();
            MetricExpressionHelper.formula(
                    parent.getMeasureExpr(),
                    column -> {
                        MetricInfoPo dependency = findMetric(column.getUnquotedColumnName());
                        graph.ifPresent(
                                g -> g.edges.add(new Edge(metricId(parent), metricId(dependency))));
                        metric(dependency);
                        if (dependency.getDefinitionType() != MetricDefinitionType.FORMULA
                                && dependency.getSourceTableId() == null)
                            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                                    .message("被引用指标须配置来源表: " + dependency.getMetricKey())
                                    .toException();
                        dependencies.add(dependency.getMetricKey());
                    });
            if (dependencies.isEmpty())
                throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                        .message("派生公式至少引用一个指标")
                        .toException();
        }

        private void sql(MetricInfoPo metric) {
            if (metric.getSourceTableId() == null) return;
            TableInfo table = table(metric.getSourceTableId());
            var inspector =
                    new SqlExpressionHelper(
                            column -> physicalColumn(metric, table, column),
                            select -> {
                                throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                                        .message("指标表达式不支持子查询")
                                        .toException();
                            },
                            all -> {
                                if (all.getClass() != AllColumns.class)
                                    throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                                            .message("指标表达式不支持带表名的通配符")
                                            .toException();
                            });
            try {
                inspector.inspect(MetricExpressionHelper.parse(metric.getMeasureExpr()));
                if (hasText(metric.getFilters()))
                    inspector.inspect(MetricExpressionHelper.parse(metric.getFilters()));
            } catch (BusinessException exception) {
                if (exception.getErrorCode() != ErrorCode.SQL_SYNTAX_UNSUPPORTED) throw exception;
                throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                        .message("不支持的指标 SQL 表达式")
                        .toException();
            }
            Optional.ofNullable(metric.getTimeField())
                    .filter(value -> hasText(value))
                    .ifPresent(value -> requireTimeField(value, metric, table));
            sources.add(table);
        }

        private void requireTimeField(String value, MetricInfoPo metric, TableInfo table) {
            if (!(MetricExpressionHelper.parse(value) instanceof Column column)) {
                throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                        .message("时间字段必须是来源表的物理列")
                        .toException();
            }
            physicalColumn(metric, table, column);
        }

        private void physicalColumn(MetricInfoPo owner, TableInfo table, Column column) {
            if (column.getTable() != null) {
                if (hasDatabaseQualifier(column.getTable()))
                    throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                            .message("不允许跨库引用")
                            .toException();
                if (!normalizeIdentifier(table.getTableName())
                        .equals(normalizeIdentifier(column.getTable().getName()))) {
                    throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                            .message("字段必须属于来源表 " + table.getTableName() + ": " + column)
                            .toException();
                }
            }
            ColumnInfo physical =
                    Optional.ofNullable(
                                    columns.getOrDefault(table.getId(), Map.of())
                                            .get(normalizeIdentifier(column.getColumnName())))
                            .filter(value -> !Boolean.FALSE.equals(value.getPhysicalStatus()))
                            .orElseThrow(
                                    () ->
                                            BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                                                    .message("物理字段不存在: " + column)
                                                    .toException());
            graph.ifPresent(
                    g -> {
                        var node = converter.toDependencyNode(table, physical);
                        g.nodes.put(node.id(), node);
                        g.edges.add(new Edge(metricId(owner), node.id()));
                    });
            referencedColumns.add(physical.getColumnName());
        }
    }

    private MetricInfoPo findMetric(String key) {
        var found = definitions.getOrDefault(key, List.of());
        if (found.size() != 1)
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("指标不存在或 key 重复: " + key)
                    .toException();
        return found.get(0);
    }

    private TableInfo table(Integer id) {
        return Optional.ofNullable(tables.get(id))
                .filter(table -> !Boolean.FALSE.equals(table.getPhysicalStatus()))
                .orElseThrow(
                        () ->
                                BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                                        .message("来源表不存在或不属于当前数据源: " + id)
                                        .toException());
    }

    private static String metricId(MetricInfoPo metric) {
        return "METRIC:" + metric.getId();
    }
}
