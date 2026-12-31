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
package io.github.malonetalk.model.converter;

import io.github.malonetalk.common.SemanticConstants;
import io.github.malonetalk.enums.LogicalTableRelationType;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.model.bo.JoinPathResultBo.ColumnPair;
import io.github.malonetalk.model.bo.JoinPathResultBo.JoinStep;
import io.github.malonetalk.model.bo.LogicalTableRelationResponse;
import io.github.malonetalk.model.bo.RelationSemanticPageBo;
import io.github.malonetalk.model.bo.RelationStatusBo;
import io.github.malonetalk.model.dto.BindLogicalTableRelationRequest;
import io.github.malonetalk.model.dto.RelationSemanticPageQuery;
import io.github.malonetalk.model.dto.UpdateLogicalTableRelationRequest;
import io.github.malonetalk.model.po.LogicalTableRelation;
import io.github.malonetalk.model.vo.LogicalTableRelationVo;
import io.github.malonetalk.utils.RequestAssertUtils;
import io.github.malonetalk.utils.SemanticUtils;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.List;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.Named;
import org.mapstruct.ReportingPolicy;
import org.springframework.beans.factory.annotation.Autowired;

/** Relation field conversion only; validation and JOIN rules belong to services and policy. */
@Mapper(
        componentModel = "spring",
        imports = SemanticUtils.class,
        unmappedTargetPolicy = ReportingPolicy.ERROR)
public abstract class LogicalRelationConverter {
    @Autowired protected RelationColumnConverter relationHelper;

    /** 将 HTTP 查询 DTO 与路径表名组装为 Service 使用的逻辑关系查询对象。 */
    public RelationSemanticPageBo toRelationPageBo(
            String tableName, RelationSemanticPageQuery query) {
        return new RelationSemanticPageBo(
                query.datasourceId(),
                tableName,
                query.page(),
                query.pageSize(),
                query.keyword(),
                query.enabled(),
                query.sortOrder());
    }

    /** 将已完成权限与关联状态检查的业务关系转换为 HTTP 响应。 */
    public abstract LogicalTableRelationVo toVo(LogicalTableRelationResponse relation);

    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "datasourceId", source = "request.datasourceId")
    @RelationFields
    public abstract LogicalTableRelation toRelation(
            String tableName, BindLogicalTableRelationRequest request);

    // Update only editable fields; an empty description clears the previous value.
    @BeanMapping(ignoreByDefault = true)
    @RelationFields
    public abstract void updateRelation(
            String tableName,
            UpdateLogicalTableRelationRequest request,
            @MappingTarget LogicalTableRelation relation);

    public LogicalTableRelationResponse toResponse(
            LogicalTableRelation relation, RelationStatusBo status) {
        return LogicalTableRelationResponse.builder()
                .id(relation.getId())
                .datasourceId(relation.getDatasourceId())
                .source(SemanticConstants.RELATION_SOURCE_LOGICAL)
                .sourceTableName(relation.getSourceTableName())
                .sourceColumnNames(
                        relationColumns(relation.getSourceColumnNamesJson(), "sourceColumnNames"))
                .targetTableName(relation.getTargetTableName())
                .targetColumnNames(
                        relationColumns(relation.getTargetColumnNamesJson(), "targetColumnNames"))
                .relationType(relationType(relation))
                .description(relation.getDescription())
                .enabled(relation.getIsEnabled())
                .invalidReason(status.invalidReason().orElse(null))
                .forwardJoinWarnings(status.forwardWarnings())
                .reverseJoinWarnings(status.reverseWarnings())
                .createTime(relation.getCreateTime())
                .updateTime(relation.getUpdateTime())
                .build();
    }

    private List<String> relationColumns(String json, String field) {
        try {
            return relationHelper.fromJson(json, field);
        } catch (BusinessException e) {
            return List.of();
        }
    }

    private LogicalTableRelationType relationType(LogicalTableRelation relation) {
        try {
            return LogicalTableRelationType.fromCode(relation.getRelationType());
        } catch (BusinessException e) {
            return LogicalTableRelationType.FOREIGN_KEY;
        }
    }

    @Named("relationTypeCode")
    protected String relationTypeCode(LogicalTableRelationType type) {
        RequestAssertUtils.requireNonNull(type, "relationType 不能为空。");
        return type.getCode();
    }

    public JoinStep toJoinStep(
            LogicalTableRelation relation,
            boolean forward,
            List<ColumnPair> pairs,
            LogicalTableRelationType cardinality) {
        return JoinStep.builder()
                .relationId(relation.getId())
                .fromTableId(forward ? relation.getSourceTableId() : relation.getTargetTableId())
                .toTableId(forward ? relation.getTargetTableId() : relation.getSourceTableId())
                .fromTable(forward ? relation.getSourceTableName() : relation.getTargetTableName())
                .toTable(forward ? relation.getTargetTableName() : relation.getSourceTableName())
                .columnPairs(pairs)
                .cardinality(cardinality)
                .description(relation.getDescription())
                .build();
    }

    @Target(ElementType.METHOD)
    @Retention(RetentionPolicy.CLASS)
    @Mapping(
            target = "sourceTableName",
            expression = "java(SemanticUtils.normalizeObjectName(tableName, \"tableName\"))")
    @Mapping(
            target = "sourceColumnNamesJson",
            expression =
                    "java(relationHelper.toJson(request.sourceColumnNames(),"
                            + " \"sourceColumnNames\"))")
    @Mapping(
            target = "targetTableName",
            expression =
                    "java(SemanticUtils.normalizeObjectName(request.targetTableName(),"
                            + " \"targetTableName\"))")
    @Mapping(
            target = "targetColumnNamesJson",
            expression =
                    "java(relationHelper.toJson(request.targetColumnNames(),"
                            + " \"targetColumnNames\"))")
    @Mapping(
            target = "relationType",
            source = "request.relationType",
            qualifiedByName = "relationTypeCode")
    @Mapping(
            target = "description",
            expression = "java(SemanticUtils.trimToNull(request.description()))")
    @Mapping(target = "isEnabled", source = "request.enabled")
    private @interface RelationFields {}
}
