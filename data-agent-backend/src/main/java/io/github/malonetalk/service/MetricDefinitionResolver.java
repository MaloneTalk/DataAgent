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
import static org.springframework.util.StringUtils.hasText;

import io.github.malonetalk.entity.ColumnInfo;
import io.github.malonetalk.entity.TableInfo;
import io.github.malonetalk.enums.MetricDefinitionType;
import io.github.malonetalk.enums.MetricValueType;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.model.bo.MetricInfoBo;
import io.github.malonetalk.model.bo.MetricResolutionBo;
import io.github.malonetalk.model.converter.MetricConverter;
import io.github.malonetalk.model.po.MetricInfoPo;
import io.github.malonetalk.model.vo.MetricDependencyGraphVo;
import io.github.malonetalk.model.vo.MetricDependencyGraphVo.Edge;
import io.github.malonetalk.model.vo.MetricDependencyGraphVo.Node;
import io.github.malonetalk.utils.JsonUtil;
import io.github.malonetalk.utils.Sha256Utils;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.statement.select.AllColumns;

/** Resolves one immutable datasource snapshot; all mutable state belongs to this call. */
@RequiredArgsConstructor
final class MetricDefinitionResolver {
    private final List<MetricInfoPo> definitions;
    private final List<TableInfo> tables;
    private final List<ColumnInfo> columns;
    private final MetricConverter converter;
    private final JsonUtil json;
    private final Map<String, MetricInfoBo> metrics = new LinkedHashMap<>();
    private final Map<String, Node> nodes = new LinkedHashMap<>();
    private final Set<Edge> edges = new LinkedHashSet<>();
    private final Map<String, TableInfo> sources = new LinkedHashMap<>();
    private final Set<String> referencedColumns = new LinkedHashSet<>();
    private final Set<String> visiting = new LinkedHashSet<>();

    MetricResolutionBo resolve(String key) {
        MetricInfoPo root = findMetric(key);
        metric(root);
        var source = Optional.ofNullable(sources.get(root.getMetricKey()));
        String hash =
                hash(
                        Arrays.asList(
                                metrics.values().stream()
                                        .map(converter::toDefinitionSnapshot)
                                        .toList(),
                                source.map(
                                                table ->
                                                        Arrays.asList(
                                                                table.getTableName(),
                                                                table.getDataGranularity(),
                                                                table.getBusinessKeyColumns()))
                                        .orElse(null)));
        var graph =
                MetricDependencyGraphVo.builder()
                        .rootId(metricId(root))
                        .nodes(List.copyOf(nodes.values()))
                        .edges(List.copyOf(edges))
                        .usedBy(List.of())
                        .definitionHash(hash)
                        .build();
        return MetricResolutionBo.builder()
                .metrics(List.copyOf(metrics.values()))
                .tableName(source.map(TableInfo::getTableName))
                .referencedColumns(Set.copyOf(referencedColumns))
                .graph(graph)
                .build();
    }

    private void metric(MetricInfoPo metric) {
        String key = metric.getMetricKey();
        if (visiting.contains(key))
            throw invalid("指标存在循环依赖: " + String.join(" → ", visiting) + " → " + key);
        if (metrics.containsKey(key)) return;
        if (visiting.size() >= 32 || metrics.size() >= 128) throw invalid("指标依赖超过允许的深度或节点数");
        visiting.add(key);
        metrics.put(key, converter.toBo(metric));
        nodes.put(metricId(metric), converter.toDependencyNode(metric));
        if (metric.getDefinitionType() == MetricDefinitionType.FORMULA) formula(metric);
        else sql(metric);
        visiting.remove(key);
    }

    private void formula(MetricInfoPo parent) {
        if (Optional.ofNullable(parent.getResultMultiplier())
                        .orElse(BigDecimal.ONE)
                        .compareTo(BigDecimal.ONE)
                != 0) throw invalid("派生指标结果倍率必须为1");
        List<TableInfo> children = new ArrayList<>();
        Set<String> currencies = new LinkedHashSet<>();
        if (parent.getValueType() == MetricValueType.MONEY) {
            Optional.ofNullable(parent.getCurrencyCode()).ifPresent(currencies::add);
        }
        MetricExpressionParser.formula(
                parent.getMeasureExpr(),
                column -> {
                    MetricInfoPo dependency = findMetric(column.getColumnName());
                    edges.add(new Edge(metricId(parent), metricId(dependency)));
                    metric(dependency);
                    if (!sources.containsKey(dependency.getMetricKey()))
                        throw invalid("被引用指标须配置来源表: " + dependency.getMetricKey());
                    children.add(sources.get(dependency.getMetricKey()));
                    if (dependency.getValueType() == MetricValueType.MONEY) {
                        Optional.ofNullable(dependency.getCurrencyCode())
                                .ifPresent(currencies::add);
                    }
                });
        if (children.isEmpty()) throw invalid("派生公式至少引用一个指标");
        if (currencies.size() > 1) throw invalid("派生指标不允许混合不同币种");
        TableInfo source = children.get(0);
        if (children.stream().anyMatch(child -> !child.getId().equals(source.getId()))) {
            throw invalid("派生指标依赖必须使用同一来源表");
        }
        sources.put(parent.getMetricKey(), source);
    }

    private void sql(MetricInfoPo metric) {
        if (metric.getSourceTableId() == null) return;
        TableInfo table = table(metric.getSourceTableId());
        var inspector =
                new SqlExpressionInspector(
                        column -> physicalColumn(metricId(metric), table, column),
                        select -> {
                            throw invalid("指标表达式不支持子查询");
                        },
                        all -> {
                            if (all.getClass() != AllColumns.class)
                                throw invalid("指标表达式不支持带表名的通配符");
                        });
        try {
            inspector.inspect(MetricExpressionParser.parse(metric.getMeasureExpr()));
            if (hasText(metric.getFilters()))
                inspector.inspect(MetricExpressionParser.parse(metric.getFilters()));
        } catch (BusinessException exception) {
            if (exception.getErrorCode() != ErrorCode.SQL_SYNTAX_UNSUPPORTED) throw exception;
            throw invalid("不支持的指标 SQL 表达式");
        }
        Optional.ofNullable(metric.getTimeField())
                .filter(value -> hasText(value))
                .ifPresent(value -> requireTimeField(value, metric, table));
        sources.put(metric.getMetricKey(), table);
    }

    private void requireTimeField(String value, MetricInfoPo metric, TableInfo table) {
        if (!(MetricExpressionParser.parse(value) instanceof Column column)) {
            throw invalid("时间字段必须是来源表的物理列");
        }
        physicalColumn(metricId(metric), table, column);
    }

    private void physicalColumn(String owner, TableInfo table, Column column) {
        if (column.getTable() != null) {
            requireSimpleTable(column);
            if (!normalizeIdentifier(table.getTableName())
                    .equals(normalizeIdentifier(column.getTable().getName()))) {
                throw invalid("字段必须属于来源表 " + table.getTableName() + ": " + column);
            }
        }
        ColumnInfo physical =
                columns.stream()
                        .filter(
                                value ->
                                        value.getTableId().equals(table.getId())
                                                && normalizeIdentifier(value.getColumnName())
                                                        .equals(
                                                                normalizeIdentifier(
                                                                        column.getColumnName())))
                        .findFirst()
                        .filter(value -> !Boolean.FALSE.equals(value.getPhysicalStatus()))
                        .orElseThrow(() -> invalid("物理字段不存在: " + column));
        String id = "COLUMN:" + physical.getId();
        String name = table.getTableName() + "." + physical.getColumnName();
        nodes.put(
                id,
                Node.builder()
                        .id(id)
                        .type("COLUMN")
                        .key(name)
                        .name(Optional.ofNullable(physical.getColumnDescription()).orElse(name))
                        .build());
        edges.add(new Edge(owner, id));
        referencedColumns.add(physical.getColumnName());
    }

    private MetricInfoPo findMetric(String key) {
        var found =
                definitions.stream()
                        .filter(
                                metric ->
                                        normalizeIdentifier(metric.getMetricKey())
                                                .equals(normalizeIdentifier(key)))
                        .toList();
        if (found.size() != 1) throw invalid("指标不存在或 key 重复: " + key);
        return found.get(0);
    }

    private TableInfo table(Integer id) {
        return tables.stream()
                .filter(table -> table.getId().equals(id))
                .filter(table -> !Boolean.FALSE.equals(table.getPhysicalStatus()))
                .findFirst()
                .orElseThrow(() -> invalid("来源表不存在或不属于当前数据源: " + id));
    }

    private void requireSimpleTable(Column column) {
        if (column.getTable() != null
                && (column.getTable().getSchemaName() != null
                        || column.getTable().getDatabase() != null
                                && column.getTable().getDatabase().getDatabaseName() != null)) {
            throw invalid("不允许跨库引用");
        }
    }

    private String hash(Object definition) {
        return Sha256Utils.sha256Hex(json.toJson(definition).getBytes(StandardCharsets.UTF_8));
    }

    private static String metricId(MetricInfoPo metric) {
        return "METRIC:" + metric.getId();
    }
}
