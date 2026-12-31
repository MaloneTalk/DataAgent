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
package io.github.malonetalk.mapper;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.github.malonetalk.model.po.RoleTablePermissionPo;
import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface RoleTablePermissionMapper extends AuditableMapper<RoleTablePermissionPo> {

    default List<RoleTablePermissionPo> selectByRoleId(Integer roleId) {
        return selectList(
                Wrappers.<RoleTablePermissionPo>lambdaQuery()
                        .eq(RoleTablePermissionPo::getRoleId, roleId)
                        .orderByAsc(
                                RoleTablePermissionPo::getDatasourceId,
                                RoleTablePermissionPo::getTableName));
    }

    default List<RoleTablePermissionPo> selectByRoleAndDatasource(
            Integer roleId, Integer datasourceId) {
        return selectList(
                Wrappers.<RoleTablePermissionPo>lambdaQuery()
                        .eq(RoleTablePermissionPo::getRoleId, roleId)
                        .eq(RoleTablePermissionPo::getDatasourceId, datasourceId)
                        .orderByAsc(RoleTablePermissionPo::getTableName));
    }

    /** 显式读取行权限。复制角色时不限定数据源。 */
    default List<RoleTablePermissionPo> selectWithPolicies(
            Integer roleId, Optional<Integer> datasourceId) {
        var query =
                Wrappers.<RoleTablePermissionPo>query()
                        .select("datasource_id", "table_name", "scope_mode", "conditions_json")
                        .eq("role_id", roleId);
        datasourceId.ifPresent(id -> query.eq("datasource_id", id));
        return selectList(query);
    }

    default int deleteByRoleAndDatasource(Integer roleId, Integer datasourceId) {
        return delete(
                Wrappers.<RoleTablePermissionPo>lambdaQuery()
                        .eq(RoleTablePermissionPo::getRoleId, roleId)
                        .eq(RoleTablePermissionPo::getDatasourceId, datasourceId));
    }

    default int deleteByRoleId(Integer roleId) {
        return delete(
                Wrappers.<RoleTablePermissionPo>lambdaQuery()
                        .eq(RoleTablePermissionPo::getRoleId, roleId));
    }

    default int deleteImportedTable(Integer datasourceId, String tableName) {
        return delete(
                Wrappers.<RoleTablePermissionPo>lambdaQuery()
                        .eq(RoleTablePermissionPo::getDatasourceId, datasourceId)
                        .eq(RoleTablePermissionPo::getTableName, tableName));
    }
}
