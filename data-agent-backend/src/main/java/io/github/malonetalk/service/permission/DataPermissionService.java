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
package io.github.malonetalk.service.permission;

import io.github.malonetalk.model.bo.DataPermissionScopeBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.po.DatasourcePo;
import java.util.Collection;
import java.util.Optional;
import java.util.Set;

/** 数据范围权限业务契约；实现与事务边界位于 impl 包。 */
public interface DataPermissionService {

    /** 读取用户在指定数据源的表授权及隐藏列，并按 CSV 发布状态收窄范围；数据源不存在时返回空范围。 */
    DataPermissionScopeBo loadScope(UserContextBo user, Integer datasourceId);

    /**
     * 为执行 SQL 或重验快照，在同一事务中读取可用表、隐藏列和行权限。
     * @param user 当前执行用户
     * @param datasourceId 待查询的数据源
     * @return 已检查 CSV 就绪状态的数据范围，普通用户缺少行规则时不得执行对应表的查询
     */
    DataPermissionScopeBo loadSqlScope(UserContextBo user, Integer datasourceId);

    /** 读取角色的表白名单和隐藏列，不过滤 CSV 发布状态；超级管理员不受角色限制，无角色用户返回空范围。 */
    DataPermissionScopeBo loadGrantedScope(UserContextBo user, Integer datasourceId);

    /** 校验当前授权及 CSV 就绪状态，返回可用于查询的表名；角色授权返回存储的物理名称，拒绝越权表。 */
    String requireTable(UserContextBo user, Integer datasourceId, String table);

    /** 判断用户是否为超级管理员或在该数据源至少拥有一个表授权；不检查数据源是否启用或 CSV 表是否就绪。 */
    boolean canDatasource(UserContextBo user, Integer datasourceId);

    /** 列出已启用且当前角色至少有表授权的数据源 ID；超级管理员获得全部已启用数据源，无角色用户返回空集。 */
    Set<Integer> accessibleDatasourceIds(UserContextBo user);

    /** 要求用户具有数据源级访问资格，否则抛出禁止访问错误；数据源启用状态与具体表列权限由后续操作检查。 */
    void requireDatasource(UserContextBo user, Integer datasourceId);

    /** 同时校验数据源属于 allowedDatasourceIds、当前用户拥有访问资格且数据源已启用，返回其连接配置。 */
    DatasourcePo requireActiveDatasource(
            UserContextBo user, Integer datasourceId, Collection<Integer> allowedDatasourceIds);

    /** 返回查询应使用的角色 ID；超级管理员返回 empty 表示不按角色过滤，普通用户未分配角色时返回 0。 */
    Optional<Integer> roleScope(UserContextBo user);
}
