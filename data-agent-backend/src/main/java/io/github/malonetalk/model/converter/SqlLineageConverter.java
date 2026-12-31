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

import static io.github.malonetalk.utils.SqlIdentifierUtils.unqualifiedKey;

import io.github.malonetalk.model.bo.AnswerProvenanceBo.ColumnUse;
import io.github.malonetalk.model.bo.AnswerProvenanceBo.TableUse;
import io.github.malonetalk.model.po.ColumnInfo;
import io.github.malonetalk.model.po.TableInfo;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/** 将已收集的物理字段引用附上语义描述，不重新执行 SQL 解析或权限判断。 */
@Component
public class SqlLineageConverter {
    public List<TableUse> toTables(
            Map<String, TableInfo> tablesByName,
            Map<String, Map<String, ColumnInfo>> columnsByTable,
            Map<String, Set<String>> usedColumns) {
        List<TableUse> tables = new ArrayList<>();
        usedColumns.forEach(
                (name, fields) -> {
                    TableInfo info = tablesByName.get(unqualifiedKey(name));
                    Map<String, ColumnInfo> known =
                            columnsByTable.getOrDefault(unqualifiedKey(name), Map.of());
                    List<ColumnUse> columns =
                            fields.stream()
                                    .map(
                                            field -> {
                                                ColumnInfo column =
                                                        known.get(unqualifiedKey(field));
                                                return new ColumnUse(
                                                        field,
                                                        column == null
                                                                ? null
                                                                : column.getColumnDescription());
                                            })
                                    .toList();
                    tables.add(
                            new TableUse(
                                    name,
                                    info == null ? null : info.getObjectType(),
                                    info == null ? null : info.getDomain(),
                                    info == null ? null : info.getTableDescription(),
                                    columns));
                });
        return tables;
    }
}
