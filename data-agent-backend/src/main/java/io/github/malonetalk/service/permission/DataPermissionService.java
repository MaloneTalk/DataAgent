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
package io.github.malonetalk.service.permission;

import io.github.malonetalk.model.bo.DataPermissionScopeBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.po.DatasourcePo;
import java.util.Collection;
import java.util.Optional;
import java.util.Set;

/** 数据范围权限业务契约；实现与事务边界位于 impl 包。 */
public interface DataPermissionService {

    /** 读取当前用户可用的数据范围，包含对象可用性与发布状态约束。 */
    DataPermissionScopeBo loadScope(UserContextBo user, Integer datasourceId);

    /** 读取授予用户的表列范围，供管理或写入校验使用。 */
    DataPermissionScopeBo loadGrantedScope(UserContextBo user, Integer datasourceId);

    /** 校验用户可访问指定表，并返回规范化表名。 */
    String requireTable(UserContextBo user, Integer datasourceId, String table);

    /** 判断用户是否可以访问指定数据源。 */
    boolean canDatasource(UserContextBo user, Integer datasourceId);

    /** 列出当前用户可访问的数据源 ID。 */
    Set<Integer> accessibleDatasourceIds(UserContextBo user);

    /** 要求用户拥有指定数据源的访问权限，否则拒绝操作。 */
    void requireDatasource(UserContextBo user, Integer datasourceId);

    /** 校验数据源已启用、属于本次调用范围且当前用户有权访问。 */
    DatasourcePo requireActiveDatasource(
            UserContextBo user, Integer datasourceId, Collection<Integer> allowedDatasourceIds);

    /** 返回需要按角色过滤的范围；管理员返回 empty，不能把缺失身份当作管理员。 */
    Optional<Integer> roleScope(UserContextBo user);
}
