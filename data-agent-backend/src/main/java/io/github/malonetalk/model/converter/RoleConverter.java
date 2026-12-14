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
package io.github.malonetalk.model.converter;

import io.github.malonetalk.model.bo.ColumnPermissionBo;
import io.github.malonetalk.model.bo.RoleBo;
import io.github.malonetalk.model.bo.RoleCapabilityLogBo;
import io.github.malonetalk.model.bo.TablePermissionBo;
import io.github.malonetalk.model.po.RoleCapabilityLogPo;
import io.github.malonetalk.model.po.RoleHiddenColumn;
import io.github.malonetalk.model.po.RoleTablePermission;
import io.github.malonetalk.model.po.SysRole;
import io.github.malonetalk.model.vo.ColumnPermissionResponse;
import io.github.malonetalk.model.vo.RoleCapabilityLogVo;
import io.github.malonetalk.model.vo.RoleResponse;
import io.github.malonetalk.model.vo.TablePermissionResponse;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/** 转换角色与数据权限的字段结构；授权校验和持久化由业务服务完成。 */
@Mapper(componentModel = "spring")
public interface RoleConverter {

    /** 将审计记录的创建人映射为权限变更操作人。 */
    @Mapping(target = "operatorId", source = "creatorId")
    RoleCapabilityLogBo toLogBo(RoleCapabilityLogPo log);

    RoleCapabilityLogVo toVo(RoleCapabilityLogBo log);

    /** 将角色业务模型转换为 HTTP 响应。 */
    RoleResponse toVo(RoleBo value);

    /** 将数据源下的表权限转换为 HTTP 响应。 */
    TablePermissionResponse toVo(TablePermissionBo value);

    /** 将单表的列权限转换为 HTTP 响应。 */
    ColumnPermissionResponse toVo(ColumnPermissionBo value);

    /** 将角色记录映射为业务模型。 */
    RoleBo toResponse(SysRole role);

    /** 按数据源分组表权限记录，转换为角色的数据范围列表。 */
    default List<TablePermissionBo> toTablePermissions(List<RoleTablePermission> permissions) {
        return permissions.stream()
                .collect(
                        Collectors.groupingBy(
                                RoleTablePermission::getDatasourceId,
                                Collectors.mapping(
                                        RoleTablePermission::getTableName, Collectors.toList())))
                .entrySet()
                .stream()
                .map(entry -> new TablePermissionBo(entry.getKey(), entry.getValue()))
                .toList();
    }

    /** 按表分组隐藏列记录，转换为每张表的列权限描述。 */
    default List<ColumnPermissionBo> toColumnPermissions(List<RoleHiddenColumn> permissions) {
        return permissions.stream()
                .collect(
                        Collectors.groupingBy(
                                RoleHiddenColumn::getTableName,
                                Collectors.mapping(
                                        RoleHiddenColumn::getColumnName, Collectors.toList())))
                .entrySet()
                .stream()
                .map(entry -> new ColumnPermissionBo(entry.getKey(), entry.getValue()))
                .toList();
    }

    /** 将已校验的表与隐藏列配置展开为持久化记录，不判断角色权限或列是否存在。 */
    default List<RoleHiddenColumn> toHiddenColumns(
            Integer roleId, Integer datasourceId, Map<String, List<String>> columnsByTable) {
        return columnsByTable.entrySet().stream()
                .flatMap(
                        entry ->
                                entry.getValue().stream()
                                        .map(
                                                column ->
                                                        toHiddenColumn(
                                                                roleId,
                                                                datasourceId,
                                                                entry.getKey(),
                                                                column)))
                .toList();
    }

    /** 映射隐藏列的业务字段；主键和审计字段由持久化层填充。 */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "roleId", source = "roleId")
    @Mapping(target = "datasourceId", source = "datasourceId")
    @Mapping(target = "tableName", source = "tableName")
    @Mapping(target = "columnName", source = "columnName")
    RoleHiddenColumn toHiddenColumn(
            Integer roleId, Integer datasourceId, String tableName, String columnName);
}
