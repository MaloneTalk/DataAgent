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

import io.github.malonetalk.model.po.ColumnInfo;
import io.github.malonetalk.utils.SemanticUtils;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 同步比较和写入共用的字段索引，保持规范化名称和首条记录优先的一致规则。 */
public final class SemanticColumnIndexHelper {
    private SemanticColumnIndexHelper() {}

    /** 按规范化字段名建立保序索引；重名保留首条，空列表返回空索引，缺失字段名时拒绝继续同步。 */
    public static Map<String, ColumnInfo> byNormalizedName(List<ColumnInfo> columns) {
        Map<String, ColumnInfo> index = new LinkedHashMap<>();
        for (ColumnInfo column : columns) {
            index.putIfAbsent(
                    SemanticUtils.normalizeObjectName(
                            column.getColumnName(), "Missing semantic columnName."),
                    column);
        }
        return index;
    }
}
