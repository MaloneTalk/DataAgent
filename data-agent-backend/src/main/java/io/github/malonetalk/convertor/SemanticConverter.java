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
package io.github.malonetalk.convertor;

import io.github.malonetalk.common.SemanticConstants;
import io.github.malonetalk.dto.semantic.ColumnSemanticResponse;
import io.github.malonetalk.dto.semantic.LogicalTableRelationResponse;
import io.github.malonetalk.dto.semantic.RelationWorkspaceColumnResponse;
import io.github.malonetalk.dto.semantic.RelationWorkspaceTableResponse;
import io.github.malonetalk.dto.semantic.TableSemanticResponse;
import io.github.malonetalk.entity.ColumnInfo;
import io.github.malonetalk.entity.LogicalTableRelation;
import io.github.malonetalk.entity.TableInfo;
import io.github.malonetalk.enums.LogicalTableRelationType;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.service.semantic.SemanticAvailabilityHelper;
import io.github.malonetalk.service.semantic.relation.JoinRelationPolicy;
import io.github.malonetalk.service.semantic.relation.LogicalTableRelationHelper;
import io.github.malonetalk.utils.SemanticUtils;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class SemanticConverter {

    private final LogicalTableRelationHelper logicalTableRelationHelper;

    public TableSemanticResponse toResponse(
            TableInfo tableInfo, Set<String> physicalColumnNames, boolean canReadKey) {
        Boolean isVisible = tableInfo.getIsVisible();
        boolean hasPhysicalTable = SemanticAvailabilityHelper.hasPhysicalTable(tableInfo);
        return TableSemanticResponse.builder()
                .id(tableInfo.getId())
                .tableName(tableInfo.getTableName())
                .objectType(tableInfo.getObjectType())
                .domain(SemanticUtils.normalizeDomain(tableInfo.getDomain()))
                .physicalTableDescription(
                        SemanticUtils.trimToNull(tableInfo.getPhysicalTableDescription()))
                .tableDescription(SemanticUtils.trimToNull(tableInfo.getTableDescription()))
                .dataGranularity(SemanticUtils.trimToNull(tableInfo.getDataGranularity()))
                .businessKeyColumns(canReadKey ? tableInfo.getBusinessKeyColumns() : null)
                .businessKeyInvalidReason(
                        canReadKey
                                ? SemanticAvailabilityHelper.businessKeyInvalidReason(
                                                tableInfo, physicalColumnNames)
                                        .orElse(null)
                                : null)
                .isVisible(isVisible)
                .hasPhysicalTable(hasPhysicalTable)
                .invalidReason(SemanticAvailabilityHelper.tableInvalidReason(tableInfo))
                .updateTime(tableInfo.getUpdateTime())
                .build();
    }

    public ColumnSemanticResponse toResponse(ColumnInfo columnInfo) {
        boolean hasPhysicalColumn = SemanticAvailabilityHelper.hasPhysicalColumn(columnInfo);
        return ColumnSemanticResponse.builder()
                .id(columnInfo.getId())
                .columnName(columnInfo.getColumnName())
                .physicalColumnDescription(
                        SemanticUtils.trimToNull(columnInfo.getPhysicalColumnDescription()))
                .columnDescription(columnInfo.getColumnDescription())
                .semanticType(columnInfo.getSemanticType())
                .typeName(SemanticUtils.trimToNull(columnInfo.getTypeName()))
                .primaryKey(columnInfo.getPrimaryKey())
                .indexInfo(SemanticUtils.trimToNull(columnInfo.getIndexInfo()))
                .isVisible(columnInfo.getIsVisible())
                .hasPhysicalColumn(hasPhysicalColumn)
                .effective(SemanticAvailabilityHelper.isColumnAvailable(columnInfo))
                .invalidReason(SemanticAvailabilityHelper.columnInvalidReason(columnInfo))
                .updateTime(columnInfo.getUpdateTime())
                .build();
    }

    public LogicalTableRelationResponse toResponse(
            LogicalTableRelation relation,
            Map<Integer, TableInfo> tables,
            List<ColumnInfo> columns,
            JoinRelationPolicy joinPolicy) {
        var invalidReason = joinPolicy.invalidReason(relation, tables, columns);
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
                .invalidReason(invalidReason.orElse(null))
                .forwardJoinWarnings(
                        invalidReason
                                .map(List::of)
                                .orElseGet(() -> joinPolicy.problems(relation, true, columns)))
                .reverseJoinWarnings(
                        invalidReason
                                .map(List::of)
                                .orElseGet(() -> joinPolicy.problems(relation, false, columns)))
                .createTime(relation.getCreateTime())
                .updateTime(relation.getUpdateTime())
                .build();
    }

    private List<String> relationColumns(String json, String field) {
        try {
            return logicalTableRelationHelper.fromJson(json, field);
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

    public RelationWorkspaceTableResponse toWorkspaceTable(
            TableInfo tableInfo, List<ColumnInfo> columns) {
        return RelationWorkspaceTableResponse.builder()
                .tableName(tableInfo.getTableName())
                .objectType(tableInfo.getObjectType())
                .domain(SemanticUtils.normalizeDomain(tableInfo.getDomain()))
                .description(
                        SemanticUtils.firstNonBlank(
                                tableInfo.getTableDescription(),
                                tableInfo.getPhysicalTableDescription()))
                .operable(SemanticAvailabilityHelper.isTableAvailable(tableInfo))
                .invalidReason(SemanticAvailabilityHelper.tableInvalidReason(tableInfo))
                .columns(columns.stream().map(this::toWorkspaceColumn).toList())
                .build();
    }

    public RelationWorkspaceColumnResponse toWorkspaceColumn(ColumnInfo columnInfo) {
        return RelationWorkspaceColumnResponse.builder()
                .columnName(columnInfo.getColumnName())
                .description(
                        SemanticUtils.firstNonBlank(
                                columnInfo.getColumnDescription(),
                                columnInfo.getPhysicalColumnDescription()))
                .typeName(SemanticUtils.trimToNull(columnInfo.getTypeName()))
                .primaryKey(columnInfo.getPrimaryKey())
                .operable(SemanticAvailabilityHelper.isColumnAvailable(columnInfo))
                .invalidReason(SemanticAvailabilityHelper.columnInvalidReason(columnInfo))
                .build();
    }
}
