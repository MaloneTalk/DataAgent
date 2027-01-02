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

import io.github.malonetalk.model.bo.DataPermissionScopeBo;
import io.github.malonetalk.model.bo.SemanticSearchBo.Schema;
import io.github.malonetalk.model.bo.TablePromptResponse;
import io.github.malonetalk.model.po.DatasourcePo;
import java.util.List;

/** 语义提示合并业务契约；实现与事务边界位于 impl 包。 */
public interface SemanticMergeService {

    /** 按授权范围合并指定领域中已发布且语义可用的表摘要。 */
    List<TablePromptResponse> listVisibleTablesByDomains(
            DatasourcePo datasource, List<String> domains, DataPermissionScopeBo scope);

    /**
     * 读取授权主表结构和完整可见的业务键。
     * @param datasource 当前会话内可用数据源
     * @param tableName 已授权主表
     * @param scope 当前用户的表列权限
     * @param includeRelations 仅在完整单表结构中加载出向关系，指定关联目标时另查路径
     * @return 过滤后的可见列、业务键及关系
     */
    Schema getTableSchema(
            DatasourcePo datasource,
            String tableName,
            DataPermissionScopeBo scope,
            boolean includeRelations);
}
