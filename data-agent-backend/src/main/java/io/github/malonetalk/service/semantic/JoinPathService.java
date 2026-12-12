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
import io.github.malonetalk.model.bo.JoinPathResultBo;
import io.github.malonetalk.model.po.DatasourcePo;
import java.util.List;

/** 在当前用户可见的语义关系图中查找有界连接方案。 */
public interface JoinPathService {
    int MAX_HOPS = 3;

    /**
     * 校验起点和目标表权限，返回保留候选问题说明的路径结果。
     * 不可用节点不能作为中间表；达到搜索预算时结果明确标记截断。
     */
    JoinPathResultBo findPaths(
            DatasourcePo datasource,
            String baseTable,
            List<String> targetTables,
            DataPermissionScopeBo scope);
}
