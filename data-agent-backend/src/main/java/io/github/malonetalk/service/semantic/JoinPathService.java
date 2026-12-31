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
package io.github.malonetalk.service.semantic;

import io.github.malonetalk.model.bo.DataPermissionScopeBo;
import io.github.malonetalk.model.bo.JoinPathResultBo;
import io.github.malonetalk.model.po.ColumnInfo;
import io.github.malonetalk.model.po.DatasourcePo;
import java.util.List;

/** 在当前用户可见的语义关系图中查找有界连接方案。 */
public interface JoinPathService {
    int MAX_HOPS = 3;

    /**
     * 复用起点表的授权列，求唯一可执行路径及相关列。路径不唯一或搜索被截断时拒绝自动选路。
     * @param datasource 当前会话的数据源
     * @param baseTable 已解析的起点表
     * @param targetTables 需要关联的目标表
     * @param scope 当前用户在此数据源的查询权限
     * @param baseColumns 同次请求内已读取并校验的起点表物理列
     */
    JoinPathResultBo.Resolved resolveUnique(
            DatasourcePo datasource,
            String baseTable,
            List<String> targetTables,
            DataPermissionScopeBo scope,
            List<ColumnInfo> baseColumns);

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
