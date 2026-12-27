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
package io.github.malonetalk.helper.permission;

import io.github.malonetalk.enums.SqlColumnType;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.helper.semantic.SemanticAvailabilityHelper;
import io.github.malonetalk.model.bo.RowPolicyBo.Condition;
import io.github.malonetalk.model.bo.RowPolicyBo.Source;
import io.github.malonetalk.model.po.ColumnInfo;
import java.util.List;

/** 保存和执行共用物理字段检查。隐藏列可在内部过滤，不能由此获得对外投影权限。 */
public final class RowPolicyHelper {
    private RowPolicyHelper() {}

    public static SqlColumnType requireType(Condition condition, List<ColumnInfo> columns) {
        var matches =
                columns.stream()
                        .filter(SemanticAvailabilityHelper::hasPhysicalColumn)
                        .filter(c -> condition.column().equals(c.getColumnName()))
                        .toList();
        if (matches.size() != 1)
            throw BusinessErrorBuilder.forType(ErrorType.ROW_POLICY_COLUMN_UNAVAILABLE)
                    .toException();
        var name = SqlColumnType.baseName(matches.get(0).getTypeName());
        var type =
                SqlColumnType.findByBaseName(name)
                        .orElseThrow(
                                () ->
                                        BusinessErrorBuilder.forType(
                                                        ErrorType.ROW_POLICY_TYPE_UNSUPPORTED)
                                                .toException());
        if (type != SqlColumnType.INTEGER && type != SqlColumnType.TEXT
                || condition.source() == Source.CURRENT_USER_ID && type != SqlColumnType.INTEGER)
            throw BusinessErrorBuilder.forType(ErrorType.ROW_POLICY_TYPE_UNSUPPORTED).toException();
        return type;
    }
}
