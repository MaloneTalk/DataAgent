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
package io.github.malonetalk.helper.permission;

import io.github.malonetalk.enums.SqlColumnType;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.helper.semantic.SemanticAvailabilityHelper;
import io.github.malonetalk.model.bo.RowPolicyBo.Condition;
import io.github.malonetalk.model.bo.RowPolicyBo.Source;
import io.github.malonetalk.model.po.ColumnInfo;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/** 保存和执行共用物理字段检查。隐藏列可在内部过滤，不能由此获得对外投影权限。 */
public final class RowPolicyHelper {
    private RowPolicyHelper() {}

    /** 隐藏列列表仍展示所有语义字段。行条件只能引用物理存在且类型受支持的字段。 */
    public static Map<String, Map<String, String>> columnTypes(List<ColumnInfo> columns) {
        var types = new LinkedHashMap<String, Map<String, String>>();
        for (var column : columns) {
            String type =
                    SemanticAvailabilityHelper.hasPhysicalColumn(column)
                            ? supportedType(column).map(Enum::name).orElse("UNAVAILABLE")
                            : "UNAVAILABLE";
            types.computeIfAbsent(column.getTableName(), key -> new LinkedHashMap<>())
                    .merge(column.getColumnName(), type, (left, right) -> "UNAVAILABLE");
        }
        return types;
    }

    private static Optional<SqlColumnType> supportedType(ColumnInfo column) {
        return SqlColumnType.findByBaseName(SqlColumnType.baseName(column.getTypeName()))
                .filter(type -> type == SqlColumnType.INTEGER || type == SqlColumnType.TEXT);
    }

    /** 隐藏列按语义列名校验，物理已缺失的列仍保留键。行过滤只允许唯一的物理匹配。 */
    public static Map<String, List<ColumnInfo>> indexColumns(List<ColumnInfo> columns) {
        var physical =
                Collectors.filtering(
                        SemanticAvailabilityHelper::hasPhysicalColumn,
                        Collectors.<ColumnInfo>toList());
        return columns.stream().collect(Collectors.groupingBy(ColumnInfo::getColumnName, physical));
    }

    public static SqlColumnType requireType(
            Condition condition, Map<String, List<ColumnInfo>> byName) {
        var matches = byName.getOrDefault(condition.column(), List.of());
        if (matches.size() != 1)
            throw BusinessErrorBuilder.forType(ErrorType.ROW_POLICY_COLUMN_UNAVAILABLE)
                    .toException();
        boolean needsInteger = condition.source() == Source.CURRENT_USER_ID;
        return supportedType(matches.get(0))
                .filter(type -> !needsInteger || type == SqlColumnType.INTEGER)
                .orElseThrow(
                        () ->
                                BusinessErrorBuilder.forType(ErrorType.ROW_POLICY_TYPE_UNSUPPORTED)
                                        .toException());
    }
}
