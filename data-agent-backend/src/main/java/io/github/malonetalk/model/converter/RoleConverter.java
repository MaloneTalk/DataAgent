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
import io.github.malonetalk.model.bo.RoleDataScopeBo;
import io.github.malonetalk.model.bo.TablePermissionBo;
import io.github.malonetalk.model.dto.RoleRequest;
import io.github.malonetalk.model.po.RoleCapabilityLogPo;
import io.github.malonetalk.model.po.RoleCapabilityPo;
import io.github.malonetalk.model.po.RoleHiddenColumnPo;
import io.github.malonetalk.model.po.RoleTablePermissionPo;
import io.github.malonetalk.model.po.SysRolePo;
import io.github.malonetalk.model.vo.ColumnPermissionResponse;
import io.github.malonetalk.model.vo.RoleCapabilityLogVo;
import io.github.malonetalk.model.vo.RoleDataScopeVo;
import io.github.malonetalk.model.vo.RoleResponse;
import io.github.malonetalk.model.vo.TablePermissionResponse;
import java.time.LocalDateTime;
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
    RoleBo toResponse(SysRolePo role);

    RoleDataScopeVo toVo(RoleDataScopeBo scope);

    /** 将新建角色的名称与描述映射为持久化对象，并写入同一创建时间。 */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "name", source = "request.name")
    @Mapping(target = "description", source = "request.description")
    @Mapping(target = "createTime", source = "now")
    @Mapping(target = "updateTime", source = "now")
    SysRolePo toPo(RoleRequest request, LocalDateTime now);

    /** 将功能权限编码组装为角色权限关联记录。 */
    default List<RoleCapabilityPo> toCapabilityRows(Integer roleId, List<String> codes) {
        return codes.stream()
                .map(
                        code -> {
                            RoleCapabilityPo row = new RoleCapabilityPo();
                            row.setRoleId(roleId);
                            row.setPermissionCode(code);
                            return row;
                        })
                .toList();
    }

    /** 按数据源分组表权限记录，转换为角色的数据范围列表。 */
    default List<TablePermissionBo> toTablePermissions(List<RoleTablePermissionPo> permissions) {
        return permissions.stream()
                .collect(
                        Collectors.groupingBy(
                                RoleTablePermissionPo::getDatasourceId,
                                Collectors.mapping(
                                        RoleTablePermissionPo::getTableName, Collectors.toList())))
                .entrySet()
                .stream()
                .map(entry -> new TablePermissionBo(entry.getKey(), entry.getValue()))
                .toList();
    }

    /** 按表分组隐藏列记录，转换为每张表的列权限描述。 */
    default List<ColumnPermissionBo> toColumnPermissions(List<RoleHiddenColumnPo> permissions) {
        return permissions.stream()
                .collect(
                        Collectors.groupingBy(
                                RoleHiddenColumnPo::getTableName,
                                Collectors.mapping(
                                        RoleHiddenColumnPo::getColumnName, Collectors.toList())))
                .entrySet()
                .stream()
                .map(entry -> new ColumnPermissionBo(entry.getKey(), entry.getValue()))
                .toList();
    }

    /** 将已校验的表名单组装为角色表权限记录。 */
    default List<RoleTablePermissionPo> toTablePermissionRows(
            Integer roleId, Integer datasourceId, List<String> tableNames) {
        return tableNames.stream()
                .map(
                        tableName -> {
                            RoleTablePermissionPo row = new RoleTablePermissionPo();
                            row.setRoleId(roleId);
                            row.setDatasourceId(datasourceId);
                            row.setTableName(tableName);
                            return row;
                        })
                .toList();
    }

    /** 将源角色的表权限复制为指定角色的新记录，不复制主键与审计字段。 */
    default List<RoleTablePermissionPo> copyTablePermissionRows(
            Integer roleId, List<RoleTablePermissionPo> source) {
        return source.stream()
                .map(
                        row -> {
                            RoleTablePermissionPo copy = new RoleTablePermissionPo();
                            copy.setRoleId(roleId);
                            copy.setDatasourceId(row.getDatasourceId());
                            copy.setTableName(row.getTableName());
                            return copy;
                        })
                .toList();
    }

    /** 将源角色的隐藏列复制为指定角色的新记录，不复制主键与审计字段。 */
    default List<RoleHiddenColumnPo> copyHiddenColumns(
            Integer roleId, List<RoleHiddenColumnPo> source) {
        return source.stream()
                .map(
                        row ->
                                toHiddenColumn(
                                        roleId,
                                        row.getDatasourceId(),
                                        row.getTableName(),
                                        row.getColumnName()))
                .toList();
    }

    /** 将已校验的表与隐藏列配置展开为持久化记录，不判断角色权限或列是否存在。 */
    default List<RoleHiddenColumnPo> toHiddenColumns(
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
    RoleHiddenColumnPo toHiddenColumn(
            Integer roleId, Integer datasourceId, String tableName, String columnName);
}
