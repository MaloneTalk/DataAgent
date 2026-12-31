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
package io.github.malonetalk.helper.provenance;

import static io.github.malonetalk.utils.SqlIdentifierUtils.unqualifiedKey;

import io.github.malonetalk.model.bo.AnswerProvenanceBo.TableUse;
import io.github.malonetalk.model.converter.SqlLineageConverter;
import io.github.malonetalk.model.po.ColumnInfo;
import io.github.malonetalk.model.po.TableInfo;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.select.Select;
import org.springframework.stereotype.Component;

/** 在执行时可见的元数据范围内解析 SQL 表列来源，供回答证据复用。 */
@Component
@RequiredArgsConstructor
public class SqlLineageHelper {
    private final SqlLineageConverter converter;

    /** 解析 SQL 使用的表列；每次调用独立收集状态，解析失败返回警告且不推断来源。 */
    public Lineage extract(String sql, List<TableInfo> tableInfo, List<ColumnInfo> columnInfo) {
        try {
            Select select = (Select) CCJSqlParserUtil.parse(sql);
            Map<String, TableInfo> tablesByName = new LinkedHashMap<>();
            tableInfo.forEach(t -> tablesByName.put(unqualifiedKey(t.getTableName()), t));
            Map<String, Map<String, ColumnInfo>> columnsByTable = new LinkedHashMap<>();
            columnInfo.forEach(
                    c ->
                            columnsByTable
                                    .computeIfAbsent(
                                            unqualifiedKey(c.getTableName()),
                                            ignored -> new LinkedHashMap<>())
                                    .put(unqualifiedKey(c.getColumnName()), c));
            var collector = new SqlLineageCollector(columnsByTable);
            collector.visitSelect(select, Map.of());
            return new Lineage(
                    converter.toTables(tablesByName, columnsByTable, collector.getUsed()),
                    collector.getWarnings());
        } catch (Exception e) {
            return new Lineage(List.of(), List.of("SQL 来源解析失败：" + e.getMessage()));
        }
    }

    /** 可确认的表列来源和解析过程中发现的限制。 */
    public record Lineage(List<TableUse> tables, List<String> warnings) {}
}
