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

import io.github.malonetalk.dto.semantic.BindLogicalTableRelationRequest;
import io.github.malonetalk.dto.semantic.UpdateLogicalTableRelationRequest;
import io.github.malonetalk.entity.LogicalTableRelation;
import io.github.malonetalk.enums.LogicalTableRelationType;
import io.github.malonetalk.model.bo.JoinPathResultBo.ColumnPair;
import io.github.malonetalk.model.bo.JoinPathResultBo.JoinStep;
import io.github.malonetalk.service.semantic.relation.LogicalTableRelationHelper;
import io.github.malonetalk.utils.RequestAssert;
import io.github.malonetalk.utils.SemanticUtils;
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
    @Autowired protected LogicalTableRelationHelper relationHelper;

    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "datasourceId", source = "request.datasourceId")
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
    public abstract LogicalTableRelation toRelation(
            String tableName, BindLogicalTableRelationRequest request);

    // Explicit fields preserve persistence identity while allowing an empty description to clear
    // it.
    @BeanMapping(ignoreByDefault = true)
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
    public abstract void updateRelation(
            String tableName,
            UpdateLogicalTableRelationRequest request,
            @MappingTarget LogicalTableRelation relation);

    @Named("relationTypeCode")
    protected String relationTypeCode(LogicalTableRelationType type) {
        RequestAssert.requireNonNull(type, "relationType 不能为空。");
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
}
