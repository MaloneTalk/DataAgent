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
package io.github.malonetalk.mapper;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.github.malonetalk.model.po.RoleTablePermission;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface RoleTablePermissionMapper extends AuditableMapper<RoleTablePermission> {

    int insertTables(
            @Param("roleId") Integer roleId,
            @Param("datasourceId") Integer datasourceId,
            @Param("tableNames") List<String> tableNames);

    default List<RoleTablePermission> selectByRoleId(Integer roleId) {
        return selectList(
                Wrappers.<RoleTablePermission>lambdaQuery()
                        .eq(RoleTablePermission::getRoleId, roleId)
                        .orderByAsc(
                                RoleTablePermission::getDatasourceId,
                                RoleTablePermission::getTableName));
    }

    default List<RoleTablePermission> selectByRoleAndDatasource(
            Integer roleId, Integer datasourceId) {
        return selectList(
                Wrappers.<RoleTablePermission>lambdaQuery()
                        .eq(RoleTablePermission::getRoleId, roleId)
                        .eq(RoleTablePermission::getDatasourceId, datasourceId)
                        .orderByAsc(RoleTablePermission::getTableName));
    }

    default int deleteByRoleAndDatasource(Integer roleId, Integer datasourceId) {
        return delete(
                Wrappers.<RoleTablePermission>lambdaQuery()
                        .eq(RoleTablePermission::getRoleId, roleId)
                        .eq(RoleTablePermission::getDatasourceId, datasourceId));
    }

    default int deleteByRoleId(Integer roleId) {
        return delete(
                Wrappers.<RoleTablePermission>lambdaQuery()
                        .eq(RoleTablePermission::getRoleId, roleId));
    }

    default int deleteImportedTable(Integer datasourceId, String tableName) {
        return delete(
                Wrappers.<RoleTablePermission>lambdaQuery()
                        .eq(RoleTablePermission::getDatasourceId, datasourceId)
                        .eq(RoleTablePermission::getTableName, tableName));
    }
}
