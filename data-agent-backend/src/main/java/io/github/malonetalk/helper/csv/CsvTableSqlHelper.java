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
package io.github.malonetalk.helper.csv;

import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.converter.CsvSchemaConverter;
import io.github.malonetalk.model.dto.CsvColumnDto;
import io.github.malonetalk.model.po.CsvImportPo;
import io.github.malonetalk.utils.CsvPhysicalNameUtils;
import java.util.List;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** CSV 托管表的公共 SQL 生成能力；仅生成语句，不执行 DDL，也不判断任务状态或业务引用。 */
@Component
@RequiredArgsConstructor
public class CsvTableSqlHelper {
    private final CsvSchemaConverter schema;

    /** 生成建表 SQL；使用系统物理名称，展示名称仅作为转义后的表和字段注释。 */
    public String buildCreateTableSql(CsvImportPo task, List<CsvColumnDto> columns) {
        String definitions =
                columns.stream().map(this::columnDefinition).collect(Collectors.joining(","));
        return "CREATE TABLE "
                + table(task)
                + " ("
                + definitions
                + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='"
                + comment(task.getDisplayName())
                + "'";
    }

    /** 按给定列顺序生成参数化 INSERT 模板，实际行值由调用方按相同顺序绑定。 */
    public String buildInsertSql(CsvImportPo task, List<CsvColumnDto> columns) {
        String placeholders = columns.stream().map(column -> "?").collect(Collectors.joining(","));
        return "INSERT INTO " + table(task) + " VALUES (" + placeholders + ")";
    }

    /** 校验任务中的系统物理表名称后生成幂等删除语句；删除权限和引用必须提前检查。 */
    public String buildDropTableSql(CsvImportPo task) {
        return "DROP TABLE IF EXISTS " + table(task);
    }

    /** 仅为系统命名空间生成删除语句；调用方必须先确认没有对应任务记录。 */
    public String buildDropOrphanTableSql(String name) {
        if (!CsvPhysicalNameUtils.isManagedTable(name)) throw invalidTable();
        return "DROP TABLE IF EXISTS `" + name + "`";
    }

    private String table(CsvImportPo task) {
        if (!CsvPhysicalNameUtils.isManagedTable(task.getPhysicalTableName())
                || !task.getId().matches("[a-f0-9]{32}")) throw invalidTable();
        return "`" + task.getPhysicalTableName() + "`";
    }

    private String columnDefinition(CsvColumnDto column) {
        return "`"
                + CsvPhysicalNameUtils.column(column.index())
                + "` "
                + schema.sqlType(column)
                + " NULL COMMENT '"
                + comment(column.name())
                + "'";
    }

    private String comment(String text) {
        return text.replace("\\", "\\\\").replace("'", "''").replace("\0", "");
    }

    private BusinessException invalidTable() {
        return BusinessErrorBuilder.forType(ErrorType.CSV_SCHEMA_INVALID)
                .message("CSV 物理表名称无效。")
                .toException();
    }
}
