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

import io.github.malonetalk.model.bo.LogicalTableRelationResponse;
import io.github.malonetalk.model.bo.PageResponse;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.dto.BindLogicalTableRelationRequest;
import io.github.malonetalk.model.dto.RelationSemanticPageQuery;
import io.github.malonetalk.model.dto.UpdateLogicalTableRelationEnabledRequest;
import io.github.malonetalk.model.dto.UpdateLogicalTableRelationRequest;
import java.util.List;

/** 当前用户的逻辑表关系读写能力；写操作由实现类持有事务边界。 */
public interface RelationSemanticService {
    /** 按数据源、来源表及筛选条件分页查询当前用户可见关系；无匹配项返回空页。 */
    PageResponse<LogicalTableRelationResponse> getRelationPage(
            RelationSemanticPageQuery query, UserContextBo user);

    /** 在数据源锁内校验权限、表列和重复关系并创建；成功返回带可用状态的关系。 */
    LogicalTableRelationResponse createRelationSemantic(
            String tableName, BindLogicalTableRelationRequest request, UserContextBo user);

    /** 在同一写事务中校验并更新指定来源表的关系；不存在或不可见时拒绝写入。 */
    LogicalTableRelationResponse updateRelationSemantic(
            String tableName, UpdateLogicalTableRelationRequest request, UserContextBo user);

    /** 仅修改启停状态；启用前重新验证关系完整性，返回是否更新成功。 */
    boolean updateRelationSemanticEnabled(
            String tableName, UpdateLogicalTableRelationEnabledRequest request, UserContextBo user);

    /** 校验关系属于指定来源表且对当前用户可见后删除，返回是否删除成功。 */
    boolean deleteRelationSemantic(
            Integer datasourceId, String tableName, Integer relationId, UserContextBo user);

    /** 先验证全部关系归属再批量删除；空集合返回 0，任一缺失导致整个事务回滚。 */
    int deleteRelationSemantics(
            Integer datasourceId, String tableName, List<Integer> relationIds, UserContextBo user);
}
