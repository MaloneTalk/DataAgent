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
import io.github.malonetalk.model.po.RoleHiddenColumnPo;
import java.util.List;
import java.util.Set;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface RoleHiddenColumnMapper extends AuditableMapper<RoleHiddenColumnPo> {

    default List<RoleHiddenColumnPo> selectByRoleId(Integer roleId) {
        return selectList(
                Wrappers.<RoleHiddenColumnPo>lambdaQuery()
                        .eq(RoleHiddenColumnPo::getRoleId, roleId)
                        .orderByAsc(
                                RoleHiddenColumnPo::getDatasourceId,
                                RoleHiddenColumnPo::getTableName,
                                RoleHiddenColumnPo::getColumnName));
    }

    default int deleteByRoleAndDatasource(Integer roleId, Integer datasourceId) {
        return delete(
                Wrappers.<RoleHiddenColumnPo>lambdaQuery()
                        .eq(RoleHiddenColumnPo::getRoleId, roleId)
                        .eq(RoleHiddenColumnPo::getDatasourceId, datasourceId));
    }

    default int deleteByRoleDatasourceAndTable(
            Integer roleId, Integer datasourceId, String tableName) {
        return delete(
                Wrappers.<RoleHiddenColumnPo>lambdaQuery()
                        .eq(RoleHiddenColumnPo::getRoleId, roleId)
                        .eq(RoleHiddenColumnPo::getDatasourceId, datasourceId)
                        .eq(RoleHiddenColumnPo::getTableName, tableName));
    }

    default List<RoleHiddenColumnPo> selectByRoleAndDatasource(
            Integer roleId, Integer datasourceId) {
        return selectList(
                Wrappers.<RoleHiddenColumnPo>lambdaQuery()
                        .eq(RoleHiddenColumnPo::getRoleId, roleId)
                        .eq(RoleHiddenColumnPo::getDatasourceId, datasourceId)
                        .orderByAsc(
                                RoleHiddenColumnPo::getTableName,
                                RoleHiddenColumnPo::getColumnName));
    }

    default int deleteByRoleId(Integer roleId) {
        return delete(
                Wrappers.<RoleHiddenColumnPo>lambdaQuery()
                        .eq(RoleHiddenColumnPo::getRoleId, roleId));
    }

    default int deleteByRoleAndTables(
            Integer roleId, Integer datasourceId, Set<String> tableNames) {
        return delete(
                Wrappers.<RoleHiddenColumnPo>lambdaQuery()
                        .eq(RoleHiddenColumnPo::getRoleId, roleId)
                        .eq(RoleHiddenColumnPo::getDatasourceId, datasourceId)
                        .in(RoleHiddenColumnPo::getTableName, tableNames));
    }

    default int deleteImportedTable(Integer datasourceId, String tableName) {
        return delete(
                Wrappers.<RoleHiddenColumnPo>lambdaQuery()
                        .eq(RoleHiddenColumnPo::getDatasourceId, datasourceId)
                        .eq(RoleHiddenColumnPo::getTableName, tableName));
    }
}
