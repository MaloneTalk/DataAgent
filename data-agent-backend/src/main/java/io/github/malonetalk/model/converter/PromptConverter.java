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

import io.github.malonetalk.common.SemanticConstants;
import io.github.malonetalk.enums.LogicalTableRelationType;
import io.github.malonetalk.model.bo.ColumnPromptResponse;
import io.github.malonetalk.model.bo.SemanticSearchBo.Schema;
import io.github.malonetalk.model.bo.TablePromptResponse;
import io.github.malonetalk.model.bo.TableRelationPromptResponse;
import io.github.malonetalk.model.po.ColumnInfo;
import io.github.malonetalk.model.po.LogicalTableRelation;
import io.github.malonetalk.model.po.TableInfo;
import io.github.malonetalk.utils.SemanticUtils;
import java.util.List;

/** 将已同步、已过滤的语义快照转换为模型提示数据，不重新判定关系或字段是否可用。 */
public final class PromptConverter {

    private PromptConverter() {}

    /** 将字段的物理属性和人工语义映射为提示字段，空白文本统一为空值。 */
    public static ColumnPromptResponse mapColumnPrompt(ColumnInfo column) {
        return ColumnPromptResponse.builder()
                .name(column.getColumnName())
                .type(SemanticUtils.trimToNull(column.getTypeName()))
                .semanticType(column.getSemanticType())
                .primaryKey(column.getPrimaryKey())
                .description(SemanticUtils.trimToNull(column.getColumnDescription()))
                .build();
    }

    /** 目录与业务词检索共享同一份表摘要。 */
    public static TablePromptResponse mapTablePrompt(TableInfo table, List<String> matchedColumns) {
        return TablePromptResponse.builder()
                .name(table.getTableName())
                .domain(SemanticUtils.normalizeDomain(table.getDomain()))
                .description(SemanticUtils.trimToNull(table.getTableDescription()))
                .dataGranularity(SemanticUtils.trimToNull(table.getDataGranularity()))
                .matchedColumns(matchedColumns)
                .build();
    }

    public static Schema schema(
            List<ColumnInfo> columns,
            List<String> keys,
            List<TableRelationPromptResponse> relations) {
        return new Schema(
                columns.stream().map(PromptConverter::mapColumnPrompt).toList(), keys, relations);
    }

    /** 组装已确认可用的逻辑关系，保持两端字段的原有配对顺序。 */
    public static TableRelationPromptResponse mapRelationPrompt(
            LogicalTableRelation relation,
            LogicalTableRelationType relationType,
            List<String> sourceColumns,
            List<String> targetColumns) {
        return TableRelationPromptResponse.builder()
                .relationType(relationType)
                .source(SemanticConstants.RELATION_SOURCE_LOGICAL)
                .sourceTableName(relation.getSourceTableName())
                .sourceColumnNames(sourceColumns)
                .targetTableName(relation.getTargetTableName())
                .targetColumnNames(targetColumns)
                .description(relation.getDescription())
                .build();
    }
}
