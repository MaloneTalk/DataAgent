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
package io.github.malonetalk.model.converter;

import io.github.malonetalk.model.bo.AnswerProvenanceBo.MetricUse;
import io.github.malonetalk.model.bo.MetricCandidateBo;
import io.github.malonetalk.model.bo.MetricChoiceBo;
import io.github.malonetalk.model.bo.MetricDefinitionSnapshotBo;
import io.github.malonetalk.model.bo.MetricDependencyGraphBo.Node;
import io.github.malonetalk.model.bo.MetricExecutionRequestBo;
import io.github.malonetalk.model.bo.MetricExecutionRequestBo.Comparison;
import io.github.malonetalk.model.bo.MetricExecutionRequestBo.Filter;
import io.github.malonetalk.model.bo.MetricExecutionRequestBo.Grain;
import io.github.malonetalk.model.bo.MetricExecutionRequestBo.Order;
import io.github.malonetalk.model.bo.MetricExecutionRequestBo.TimeRange;
import io.github.malonetalk.model.bo.MetricInfoBo;
import io.github.malonetalk.model.bo.MetricLookupBo;
import io.github.malonetalk.model.bo.MetricLookupBo.Match;
import io.github.malonetalk.model.bo.MetricLookupBo.MatchField;
import io.github.malonetalk.model.bo.MetricLookupBo.Status;
import io.github.malonetalk.model.bo.MetricLookupBo.Target;
import io.github.malonetalk.model.bo.MetricLookupBo.TermKey;
import io.github.malonetalk.model.bo.MetricResolutionBo;
import io.github.malonetalk.model.bo.MetricSummaryBo;
import io.github.malonetalk.model.dto.MetricCreateDto;
import io.github.malonetalk.model.dto.MetricUpdateDto;
import io.github.malonetalk.model.po.ColumnInfo;
import io.github.malonetalk.model.po.MetricInfoPo;
import io.github.malonetalk.model.po.TableInfo;
import io.github.malonetalk.model.vo.MetricInfoVo;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.Named;
import org.mapstruct.NullValuePropertyMappingStrategy;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface MetricConverter {

    io.github.malonetalk.model.vo.MetricDependencyGraphVo toGraphVo(
            io.github.malonetalk.model.bo.MetricDependencyGraphBo graph);

    MetricInfoBo toBo(MetricInfoPo po);

    default Optional<Integer> toOptional(Integer value) {
        return Optional.ofNullable(value);
    }

    default Integer toNullable(Optional<Integer> value) {
        return value.orElse(null);
    }

    @Mapping(target = "createTime", ignore = true)
    @Mapping(target = "updateTime", ignore = true)
    MetricDefinitionSnapshotBo toDefinitionSnapshot(MetricInfoBo metric);

    MetricInfoVo toVo(MetricInfoBo bo);

    @Mapping(target = "description", qualifiedByName = "summaryDescription")
    MetricSummaryBo toSummary(MetricInfoBo metric);

    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "metricKey", source = "metricKey")
    @Mapping(target = "name", source = "name")
    @Mapping(target = "description", qualifiedByName = "summaryDescription")
    @Mapping(target = "valueType", source = "valueType")
    @Mapping(target = "unit", source = "unit")
    @Mapping(target = "currencyCode", source = "currencyCode")
    MetricCandidateBo toSuggestion(MetricInfoBo metric);

    List<MetricCandidateBo> toSuggestions(List<MetricInfoBo> metrics);

    /** 将工具边界的缺省参数统一转换为内部查询请求。 */
    default MetricExecutionRequestBo toExecutionRequest(
            List<String> keys,
            List<String> dimensions,
            TimeRange range,
            Grain grain,
            Comparison comparison,
            List<Filter> filters,
            List<Order> order,
            Integer limit) {
        return MetricExecutionRequestBo.builder()
                .metricKeys(keys)
                .dimensions(dimensions == null ? List.of() : dimensions)
                .timeRange(Optional.ofNullable(range))
                .timeGrain(Optional.ofNullable(grain))
                .comparison(Optional.ofNullable(comparison))
                .filters(filters == null ? List.of() : filters)
                .orderBy(order == null ? List.of() : order)
                .limit(Optional.ofNullable(limit))
                .build();
    }

    /** 仅展示经过可见性校验的物理时间列，不能回传原始表达式。 */
    default MetricCandidateBo toCandidate(MetricResolutionBo resolution, boolean resolved) {
        var metric = resolution.root();
        var match = resolved ? resolution.match() : Optional.<Match>empty();
        return MetricCandidateBo.builder()
                .metricKey(metric.getMetricKey())
                .name(metric.getName())
                .description(summaryDescription(metric.getDescription()))
                .sourceTable(resolution.tableName().orElseThrow())
                .timeField(resolution.timeField().orElse(null))
                .calculationType(resolved ? metric.getCalculationType() : null)
                .matchedTerm(match.map(Match::term).orElse(null))
                .matchedBy(match.map(Match::field).orElse(null))
                .valueType(metric.getValueType())
                .unit(metric.getUnit())
                .currencyCode(metric.getCurrencyCode())
                .build();
    }

    /** 目录、候选和维度提示使用短说明。 */
    @Named("summaryDescription")
    default String summaryDescription(String description) {
        if (description == null || description.codePointCount(0, description.length()) <= 80)
            return description;
        return description.substring(0, description.offsetByCodePoints(0, 79)) + "…";
    }

    default MetricLookupBo toKeyLookup(MetricResolutionBo resolution, String key) {
        var match = new Match(key, MatchField.KEY);
        return MetricLookupBo.resolved(List.of(resolution.withMatch(Optional.of(match))));
    }

    /** 缺项时只发布逐项目标诊断，不返回可用于确认、执行的候选组或已读版本。 */
    default MetricLookupBo incomplete(
            Map<String, List<TermKey>> visible, Map<String, List<MetricInfoBo>> suggestions) {
        var targets = new ArrayList<Target>();
        visible.forEach(
                (query, exact) -> {
                    var related = toSuggestions(suggestions.getOrDefault(query, List.of()));
                    Status status;
                    if (exact.isEmpty())
                        status = related.isEmpty() ? Status.NOT_FOUND : Status.PARTIAL;
                    else status = exact.size() == 1 ? Status.RESOLVED : Status.AMBIGUOUS;
                    targets.add(new Target(query, status, related));
                });
        var status =
                targets.stream().allMatch(t -> t.status() == Status.NOT_FOUND)
                        ? Status.NOT_FOUND
                        : Status.PARTIAL;
        return new MetricLookupBo(status, List.of(), List.of(), targets);
    }

    /** 复用本次检索已授权的定义，按命中顺序组装结果。 */
    default MetricLookupBo toLookup(
            MetricLookupBo.Matches matches,
            Map<String, MetricResolutionBo> byKey,
            Map<String, List<TermKey>> visibleTerms) {
        // 仅当同一 key 参与歧义且对应多个词时才省略命中词，其他指标仍展示首个可读命中。
        var ambiguousKeys =
                matches.conflicts().stream()
                        .flatMap(group -> group.candidates().stream())
                        .collect(Collectors.toSet());
        var matched = new HashMap<String, MetricResolutionBo>();
        for (var entry : visibleTerms.entrySet()) {
            for (var candidate : entry.getValue()) {
                var key = candidate.key();
                var resolution = byKey.get(key);
                if (!matched.containsKey(key)) {
                    var match = new Match(entry.getKey(), candidate.field());
                    matched.put(key, resolution.withMatch(Optional.of(match)));
                } else if (ambiguousKeys.contains(key)) matched.put(key, resolution);
            }
        }
        var selected = matches.candidates().stream().map(matched::get).toList();
        if (matches.conflicts().isEmpty()) return MetricLookupBo.resolved(selected);
        var groups = matches.conflicts().stream().map(group -> group.map(matched::get)).toList();
        return MetricLookupBo.ambiguous(selected, groups);
    }

    @Mapping(target = "stage", constant = "EXECUTED")
    @Mapping(target = "key", source = "bo.metricKey")
    @Mapping(target = "rootKey", source = "version.metricKey")
    @Mapping(
            target = "resultMultiplier",
            expression =
                    "java(bo.getResultMultiplier() == null ? \"1\" :"
                            + " bo.getResultMultiplier().stripTrailingZeros().toPlainString())")
    MetricUse toMetricUse(MetricInfoBo bo, MetricChoiceBo version, String comparison);

    /** 检索仅为聊天证据保留根标识和版本，不能附带公式或依赖定义。 */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "key", source = "version.metricKey")
    @Mapping(target = "rootKey", source = "version.metricKey")
    @Mapping(target = "name", source = "metric.name")
    @Mapping(target = "datasourceId", source = "metric.datasourceId")
    @Mapping(target = "definitionHash", source = "version.definitionHash")
    @Mapping(target = "stage", constant = "RESOLVED")
    MetricUse toResolvedUse(MetricInfoBo metric, MetricChoiceBo version);

    /** 两个列表均按本轮已确认的根指标顺序生成。 */
    default List<MetricUse> toResolvedUses(
            List<MetricResolutionBo> resolved, List<MetricChoiceBo> selected) {
        return IntStream.range(0, resolved.size())
                .mapToObj(i -> toResolvedUse(resolved.get(i).root(), selected.get(i)))
                .toList();
    }

    /** 依赖沿用本次执行的根版本，证据与查询使用同一份已授权定义。 */
    default List<MetricUse> metricUses(
            MetricResolutionBo resolution,
            MetricChoiceBo version,
            Optional<Comparison> comparison) {
        return resolution.metrics().stream()
                .map(m -> toMetricUse(m, version, comparison.map(Enum::name).orElse(null)))
                .toList();
    }

    @Mapping(target = "id", expression = "java(\"METRIC:\" + metric.getId())")
    @Mapping(target = "type", source = "definitionType", defaultValue = "SQL")
    @Mapping(target = "key", source = "metricKey")
    @Mapping(target = "expression", source = "measureExpr")
    Node toDependencyNode(MetricInfoPo metric);

    default Node toDependencyNode(TableInfo table, ColumnInfo column) {
        String key = table.getTableName() + "." + column.getColumnName();
        return Node.builder()
                .id("COLUMN:" + column.getId())
                .type("COLUMN")
                .key(key)
                .name(Optional.ofNullable(column.getColumnDescription()).orElse(key))
                .build();
    }

    /** insert 用：只映射客户端可编辑字段，datasourceId/metricKey 由 Service 归一化后设置。 */
    @Mapping(target = "datasourceId", ignore = true)
    @Mapping(target = "metricKey", ignore = true)
    MetricInfoPo toPoForInsert(MetricCreateDto dto);

    /** update 用：仅覆盖 DTO 中非 null 字段，未提供的字段保持原值（空串可清空）。 */
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    void toPoForUpdate(MetricUpdateDto dto, @MappingTarget MetricInfoPo po);
}
