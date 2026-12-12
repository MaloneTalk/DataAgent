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
package io.github.malonetalk.service.semantic;

import io.github.malonetalk.model.bo.ColumnPromptResponse;
import io.github.malonetalk.model.bo.ColumnSemanticResponse;
import io.github.malonetalk.model.bo.PageResponse;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.dto.ColumnSemanticPageQuery;
import io.github.malonetalk.model.dto.ColumnSemanticUpdateRequest;
import java.util.List;

/** 列语义业务契约；实现与事务边界位于 impl 包。 */
public interface ColumnSemanticService {

    /** 按用户可见范围分页查询表的列语义。 */
    PageResponse<ColumnSemanticResponse> getColumnPage(
            ColumnSemanticPageQuery query, UserContextBo user);

    /** 校验字段归属和权限后更新列语义，不覆盖物理元数据。 */
    void updateColumnSemantic(
            String tableName, ColumnSemanticUpdateRequest request, UserContextBo user);

    /** 组合已同步且语义可见的物理字段与业务描述，供表结构提示使用；用户数据权限由调用方检查。 */
    List<ColumnPromptResponse> getMergedTableSchema(Integer datasourceId, String tableName);

    /** 恢复物理描述和默认可见性，清除语义类型；物理已缺失的字段删除记录。 */
    void resetColumnSemantic(
            Integer datasourceId, String tableName, String columnName, UserContextBo user);

    /** 按同一重置规则批量处理字段语义，并返回实际更新或删除的记录数。 */
    int resetColumnSemantics(
            Integer datasourceId, String tableName, List<String> columnNames, UserContextBo user);
}
