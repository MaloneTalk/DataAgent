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

import static io.github.malonetalk.common.SemanticConstants.METRIC_CANDIDATE_DISPLAY_LIMIT;

import io.github.malonetalk.model.bo.AnswerProvenanceBo.MetricUse;
import io.github.malonetalk.model.bo.MetricCandidateBo;
import io.github.malonetalk.model.bo.MetricDependencyGraphBo.Node;
import io.github.malonetalk.model.bo.MetricInfoBo;
import io.github.malonetalk.model.bo.MetricLookupBo;
import io.github.malonetalk.model.bo.MetricSummaryBo;
import io.github.malonetalk.model.bo.ToolResultBo;
import io.github.malonetalk.model.dto.MetricCreateDto;
import io.github.malonetalk.model.dto.MetricUpdateDto;
import io.github.malonetalk.model.po.ColumnInfo;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.model.po.MetricInfoPo;
import io.github.malonetalk.model.po.TableInfo;
import io.github.malonetalk.model.vo.MetricInfoVo;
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
    MetricInfoVo toDefinitionSnapshot(MetricInfoBo metric);

    MetricInfoVo toVo(MetricInfoBo bo);

    @Mapping(target = "description", qualifiedByName = "summaryDescription")
    MetricSummaryBo toSummary(MetricInfoBo metric);

    /** 目录正文和元数据使用同一份短说明，精确读取保留完整口径。 */
    @Named("summaryDescription")
    default String summaryDescription(String description) {
        if (description == null || description.codePointCount(0, description.length()) <= 80)
            return description;
        return description.substring(0, description.offsetByCodePoints(0, 79)) + "…";
    }

    MetricCandidateBo toCandidate(MetricInfoBo bo);

    @Mapping(target = "key", source = "metricKey")
    MetricUse toMetricUse(MetricInfoBo bo);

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

    /** 仅追加本次实际使用的口径证据，查询 SQL 和数据仍保存在私有快照。 */
    default ToolResultBo withMetrics(ToolResultBo preview, List<MetricInfoBo> metrics) {
        var metadata = new LinkedHashMap<>(preview.metadata());
        metadata.put("metrics", metrics.stream().map(this::toMetricUse).toList());
        return new ToolResultBo(preview.text(), metadata);
    }

    default ToolResultBo toToolResult(MetricLookupBo lookup, DatasourcePo datasource) {
        return toToolResult(
                lookup, datasource, lookup.text(), lookup.resolvedMetric().stream().toList());
    }

    default ToolResultBo toToolResult(
            MetricLookupBo lookup,
            DatasourcePo datasource,
            String text,
            List<MetricInfoBo> definitions) {
        return new ToolResultBo(
                text,
                Map.of(
                        "metrics",
                        definitions.stream().map(this::toMetricUse).toList(),
                        "lookupStatus",
                        lookup.status().name(),
                        "requiresClarification",
                        lookup.requiresClarification(),
                        "candidates",
                        lookup.candidates().stream()
                                .limit(METRIC_CANDIDATE_DISPLAY_LIMIT)
                                .map(this::toCandidate)
                                .toList(),
                        "candidateCount",
                        lookup.candidates().size(),
                        "datasourceId",
                        datasource.getId(),
                        "datasourceName",
                        datasource.getName()));
    }

    /** insert 用：只映射客户端可编辑字段，datasourceId/metricKey 由 Service 归一化后设置。 */
    @Mapping(target = "datasourceId", ignore = true)
    @Mapping(target = "metricKey", ignore = true)
    MetricInfoPo toPoForInsert(MetricCreateDto dto);

    /** update 用：仅覆盖 DTO 中非 null 字段，未提供的字段保持原值（空串可清空）。 */
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    void toPoForUpdate(MetricUpdateDto dto, @MappingTarget MetricInfoPo po);
}
