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

import io.github.malonetalk.entity.ColumnInfo;
import io.github.malonetalk.entity.TableInfo;
import io.github.malonetalk.model.bo.ColumnSemanticResponse;
import io.github.malonetalk.model.bo.RelationWorkspaceColumnResponse;
import io.github.malonetalk.model.bo.RelationWorkspaceTableResponse;
import io.github.malonetalk.model.bo.SemanticStatusBo;
import io.github.malonetalk.model.bo.TableSemanticResponse;
import io.github.malonetalk.utils.SemanticUtils;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
public class SemanticConverter {

    public TableSemanticResponse toResponse(
            TableInfo tableInfo,
            SemanticStatusBo status,
            Optional<String> businessKeyInvalidReason,
            boolean canReadKey) {
        Boolean isVisible = tableInfo.getIsVisible();
        boolean hasPhysicalTable = status.physical();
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
                .businessKeyInvalidReason(canReadKey ? businessKeyInvalidReason.orElse(null) : null)
                .isVisible(isVisible)
                .hasPhysicalTable(hasPhysicalTable)
                .invalidReason(status.invalidReason().orElse(null))
                .updateTime(tableInfo.getUpdateTime())
                .build();
    }

    public ColumnSemanticResponse toResponse(ColumnInfo columnInfo, SemanticStatusBo status) {
        boolean hasPhysicalColumn = status.physical();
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
                .effective(status.available())
                .invalidReason(status.invalidReason().orElse(null))
                .updateTime(columnInfo.getUpdateTime())
                .build();
    }

    public RelationWorkspaceTableResponse toWorkspaceTable(
            TableInfo tableInfo,
            List<RelationWorkspaceColumnResponse> columns,
            SemanticStatusBo status) {
        return RelationWorkspaceTableResponse.builder()
                .tableName(tableInfo.getTableName())
                .objectType(tableInfo.getObjectType())
                .domain(SemanticUtils.normalizeDomain(tableInfo.getDomain()))
                .description(
                        SemanticUtils.firstNonBlank(
                                tableInfo.getTableDescription(),
                                tableInfo.getPhysicalTableDescription()))
                .operable(status.available())
                .invalidReason(status.invalidReason().orElse(null))
                .columns(columns)
                .build();
    }

    public RelationWorkspaceColumnResponse toWorkspaceColumn(
            ColumnInfo columnInfo, SemanticStatusBo status) {
        return RelationWorkspaceColumnResponse.builder()
                .columnName(columnInfo.getColumnName())
                .description(
                        SemanticUtils.firstNonBlank(
                                columnInfo.getColumnDescription(),
                                columnInfo.getPhysicalColumnDescription()))
                .typeName(SemanticUtils.trimToNull(columnInfo.getTypeName()))
                .primaryKey(columnInfo.getPrimaryKey())
                .operable(status.available())
                .invalidReason(status.invalidReason().orElse(null))
                .build();
    }
}
