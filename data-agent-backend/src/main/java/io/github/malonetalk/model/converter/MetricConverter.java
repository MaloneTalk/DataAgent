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
import io.github.malonetalk.model.bo.MetricResolutionBo;
import io.github.malonetalk.model.bo.MetricSearchIndexBo;
import io.github.malonetalk.model.bo.MetricSummaryBo;
import io.github.malonetalk.model.dto.MetricCreateDto;
import io.github.malonetalk.model.dto.MetricUpdateDto;
import io.github.malonetalk.model.po.ColumnInfo;
import io.github.malonetalk.model.po.MetricInfoPo;
import io.github.malonetalk.model.po.TableInfo;
import io.github.malonetalk.model.vo.MetricInfoVo;
import io.github.malonetalk.utils.MetricAliasUtils;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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

    @Mapping(target = "description", qualifiedByName = "summaryDescription")
    @Mapping(target = "sourceTable", ignore = true)
    @Mapping(target = "timeField", ignore = true)
    MetricCandidateBo toSuggestion(MetricInfoBo metric);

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
    default MetricCandidateBo toCandidate(MetricResolutionBo resolution) {
        var metric = resolution.root();
        return new MetricCandidateBo(
                metric.getMetricKey(),
                metric.getName(),
                summaryDescription(metric.getDescription()),
                resolution.tableName().orElseThrow(),
                resolution.timeField().orElse(null));
    }

    /** 目录、候选和维度提示使用短说明。 */
    @Named("summaryDescription")
    default String summaryDescription(String description) {
        if (description == null || description.codePointCount(0, description.length()) <= 80)
            return description;
        return description.substring(0, description.offsetByCodePoints(0, 79)) + "…";
    }

    /** 复用本次已授权定义，待选组绑定实际命中的检索版本。 */
    default MetricLookupBo toLookup(
            MetricLookupBo.Matches matches,
            Map<String, MetricResolutionBo> byKey,
            long searchVersion) {
        var selected = matches.candidates().stream().map(byKey::get).toList();
        if (matches.conflicts().isEmpty()) return MetricLookupBo.resolved(selected);
        var groups = matches.conflicts().stream().map(group -> group.map(byKey::get)).toList();
        return MetricLookupBo.ambiguous(searchVersion, selected, groups);
    }

    /** 分页填充新索引，只保留检索词和 key。同名与共享别名在授权后消歧。 */
    final class SearchTerms {
        private final Map<String, List<String>> terms = new LinkedHashMap<>();
        private final Map<String, List<String>> keys = new LinkedHashMap<>();

        public MetricSearchIndexBo build(long version) {
            return new MetricSearchIndexBo(version, terms, keys);
        }

        public void add(List<MetricInfoPo> rows) {
            for (var row : rows) {
                String key = row.getMetricKey();
                if (key == null || key.isBlank()) continue;
                keys.computeIfAbsent(MetricAliasUtils.normalize(key), ignored -> new ArrayList<>())
                        .add(key);
                for (String term : MetricAliasUtils.searchTerms(row.getName(), row.getAliases()))
                    terms.computeIfAbsent(term, ignored -> new ArrayList<>()).add(key);
            }
        }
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

    /** 只从本轮已确认的根指标生成聊天证据，按 ID 关联对应的版本。 */
    default List<MetricUse> toResolvedUses(
            List<MetricResolutionBo> resolved, List<MetricChoiceBo> selected) {
        var versions = new HashMap<Integer, MetricChoiceBo>();
        selected.forEach(choice -> versions.put(choice.id(), choice));
        return resolved.stream()
                .map(MetricResolutionBo::root)
                .map(root -> toResolvedUse(root, versions.get(root.getId())))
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
