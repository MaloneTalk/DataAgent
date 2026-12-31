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
package io.github.malonetalk.helper.semantic;

import io.github.malonetalk.enums.ColumnInvalidReasonEnum;
import io.github.malonetalk.enums.TableInvalidReasonEnum;
import io.github.malonetalk.model.bo.SemanticStatusBo;
import io.github.malonetalk.model.po.ColumnInfo;
import io.github.malonetalk.model.po.TableInfo;
import io.github.malonetalk.utils.SemanticUtils;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/** 根据传入的表列快照判断语义可用性；不查库、不授予访问权限，也不修改记录。 */
public final class SemanticAvailabilityHelper {

    private SemanticAvailabilityHelper() {}

    /** 汇总表的物理存在性、展示可用性和失效原因，供转换器直接组装响应。 */
    public static SemanticStatusBo status(TableInfo table) {
        return new SemanticStatusBo(
                hasPhysicalTable(table),
                isTableAvailable(table),
                Optional.ofNullable(tableInvalidReason(table)));
    }

    /** 汇总列的物理存在性、展示可用性和失效原因，供转换器直接组装响应。 */
    public static SemanticStatusBo status(ColumnInfo column) {
        return new SemanticStatusBo(
                hasPhysicalColumn(column),
                isColumnAvailable(column),
                Optional.ofNullable(columnInvalidReason(column)));
    }

    /** 仅当表未被隐藏且物理对象未明确缺失时返回 true；这不等同于用户已获授权。 */
    public static boolean isTableAvailable(TableInfo tableInfo) {
        Objects.requireNonNull(tableInfo, "tableInfo should not be null");
        return Boolean.TRUE.equals(tableInfo.getIsVisible()) && hasPhysicalTable(tableInfo);
    }

    /** 仅当列未被隐藏且物理字段未明确缺失时返回 true，不检查用户列权限。 */
    public static boolean isColumnAvailable(ColumnInfo columnInfo) {
        Objects.requireNonNull(columnInfo, "columnInfo should not be null");
        return Boolean.TRUE.equals(columnInfo.getIsVisible()) && hasPhysicalColumn(columnInfo);
    }

    /** 判断物理表是否未明确缺失；旧记录的 null 状态沿用存在处理的兼容规则。 */
    public static boolean hasPhysicalTable(TableInfo tableInfo) {
        Objects.requireNonNull(tableInfo, "tableInfo should not be null");
        return !Boolean.FALSE.equals(tableInfo.getPhysicalStatus());
    }

    /** 判断物理列是否未明确缺失；旧记录的 null 状态沿用存在处理的兼容规则。 */
    public static boolean hasPhysicalColumn(ColumnInfo columnInfo) {
        Objects.requireNonNull(columnInfo, "columnInfo should not be null");
        return !Boolean.FALSE.equals(columnInfo.getPhysicalStatus());
    }

    /** 返回表不可用的展示原因；可用时返回 null，物理缺失的优先级高于隐藏。 */
    public static String tableInvalidReason(TableInfo tableInfo) {
        if (isTableAvailable(tableInfo)) {
            return null;
        }
        if (!hasPhysicalTable(tableInfo)) {
            return TableInvalidReasonEnum.PHYSICAL_TABLE_NOT_FOUND.getReason();
        }
        return TableInvalidReasonEnum.TABLE_HIDDEN.getReason();
    }

    /** 返回列不可用的展示原因；可用时返回 null，物理缺失的优先级高于隐藏。 */
    public static String columnInvalidReason(ColumnInfo columnInfo) {
        if (isColumnAvailable(columnInfo)) {
            return null;
        }
        if (!hasPhysicalColumn(columnInfo)) {
            return ColumnInvalidReasonEnum.PHYSICAL_COLUMN_NOT_FOUND.getReason();
        }
        return ColumnInvalidReasonEnum.COLUMN_HIDDEN.getReason();
    }

    /** 组装对象不可用提示；原因未提供时使用统一的 unavailable 文案。 */
    public static String unavailableMessage(String fieldName, String objectName, String reason) {
        String fallbackReason = reason == null || reason.isBlank() ? "unavailable" : reason;
        return fieldName + " " + objectName + " is unavailable: " + fallbackReason;
    }

    /** 检查已配置业务唯一键是否仍引用现存物理列；未配置或仍有效时返回 empty。调用方传入规范化列名集合。 */
    public static Optional<String> businessKeyInvalidReason(
            TableInfo table, Set<String> physicalColumnNames) {
        if (table.getBusinessKeyColumns().isEmpty()) {
            return Optional.empty();
        }
        if (!hasPhysicalTable(table)) {
            return Optional.of("数据库对象缺失，业务唯一键已失效");
        }
        boolean missingColumn =
                table.getBusinessKeyColumns().stream()
                        .map(name -> SemanticUtils.normalizeObjectName(name, "业务唯一键字段不能为空"))
                        .anyMatch(name -> !physicalColumnNames.contains(name));
        return missingColumn ? Optional.of("业务唯一键字段缺失，请重新选择") : Optional.empty();
    }
}
