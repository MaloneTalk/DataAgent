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

import io.github.malonetalk.model.bo.ColumnPromptResponse;
import java.util.List;

/** 将已准备好的表字段信息渲染为工具提示文本；调用方负责提前完成权限与可用性过滤。 */
public final class TableSchemaConverter {
    private TableSchemaConverter() {}

    /** 按传入顺序输出字段类型、语义、主键、索引及描述，缺失类型使用 UNKNOWN。 */
    public static String formatTableSchema(String tableName, List<ColumnPromptResponse> columns) {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format("Schema of table %s:%n", tableName));
        sb.append("  Columns:\n");
        for (ColumnPromptResponse col : columns) {
            String type = col.type() == null ? "UNKNOWN" : col.type();
            sb.append(String.format("    - %s (%s)", col.name(), type));
            if (col.semanticType() != null) {
                sb.append(String.format(" [SEMANTIC: %s]", col.semanticType()));
            }
            if (Boolean.TRUE.equals(col.primaryKey())) {
                sb.append(" [PRIMARY KEY]");
            }
            if (col.indexInfo() != null) {
                sb.append(String.format(" [INDEX_PART: %s]", col.indexInfo()));
            }
            if (col.description() != null) {
                sb.append(String.format(" - %s", col.description()));
            }
            sb.append("\n");
        }
        return sb.toString();
    }
}
