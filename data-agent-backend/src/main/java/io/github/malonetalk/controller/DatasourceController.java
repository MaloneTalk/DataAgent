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
package io.github.malonetalk.controller;

import io.github.malonetalk.annotation.CliOperation;
import io.github.malonetalk.annotation.CliOperationParam;
import io.github.malonetalk.annotation.RequirePermission;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.enums.Status;
import io.github.malonetalk.model.converter.DatasourceConverter;
import io.github.malonetalk.model.dto.DatasourceDto;
import io.github.malonetalk.model.holder.UserContextHolder;
import io.github.malonetalk.model.vo.BooleanVo;
import io.github.malonetalk.model.vo.DatasourceColumnsVo;
import io.github.malonetalk.model.vo.DatasourceObjectVo;
import io.github.malonetalk.model.vo.DatasourceOptionVo;
import io.github.malonetalk.model.vo.DatasourceTestVo;
import io.github.malonetalk.model.vo.DatasourceVo;
import io.github.malonetalk.model.vo.ListVo;
import io.github.malonetalk.model.vo.PhysicalTableInfoVo;
import io.github.malonetalk.service.datasource.DatasourceInspectionService;
import io.github.malonetalk.service.datasource.DatasourceQueryService;
import io.github.malonetalk.service.datasource.DatasourceService;
import io.github.malonetalk.service.permission.DatasourceOptionService;
import io.github.malonetalk.service.semantic.SemanticObjectQueryService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.AllArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@AllArgsConstructor
@RequestMapping("/api/datasource")
public class DatasourceController {

    private final DatasourceService dataSourceService;
    private final DatasourceQueryService queries;
    private final DatasourceInspectionService datasourceInspectionService;
    private final SemanticObjectQueryService metadata;
    private final DatasourceOptionService datasourceOptions;
    private final UserContextHolder holder;
    private final DatasourceConverter datasourceConverter;

    @CliOperation(
            name = "datasource.list",
            description = "列出当前用户有权查看的数据源（包含未启用数据源），用于选择配置目标。",
            readOnly = true)
    @GetMapping
    @RequirePermission(PermissionEnum.DATA_DATASOURCE_READ)
    public ListVo<DatasourceVo> findAll() {
        List<DatasourceVo> list =
                queries.findAllViews().stream().map(datasourceConverter::toVo).toList();
        return new ListVo<>(list);
    }

    @CliOperation(name = "datasource.get", description = "读取指定数据源的连接配置摘要，不返回密码。", readOnly = true)
    @GetMapping("/{id}")
    @RequirePermission(PermissionEnum.DATA_DATASOURCE_READ)
    public DatasourceVo findById(@PathVariable Integer id) {
        return datasourceConverter.toVo(queries.requireById(id));
    }

    /** 保留表和视图名称列表的兼容格式。 */
    @GetMapping("/{id}/tables")
    @RequirePermission(PermissionEnum.SYS_ROLE_GRANT)
    public ListVo<String> listTableNames(@PathVariable Integer id) {
        return new ListVo<>(metadata.tableNames(id));
    }

    @GetMapping("/{id}/objects")
    @RequirePermission(PermissionEnum.SYS_ROLE_GRANT)
    public ListVo<DatasourceObjectVo> listObjects(@PathVariable Integer id) {
        return new ListVo<>(
                metadata.objects(id).stream().map(datasourceConverter::toObjectVo).toList());
    }

    /** 返回某数据源下所有表的列名，供列级权限配置使用。 */
    @GetMapping("/{id}/columns")
    @RequirePermission(PermissionEnum.SYS_ROLE_GRANT)
    public DatasourceColumnsVo listAllColumns(@PathVariable Integer id) {
        return new DatasourceColumnsVo(metadata.columns(id));
    }

    @CliOperation(
            name = "datasource.create",
            description = "创建数据库数据源；创建前会测试连接，成功后的数据源初始为停用状态；写入前需用户确认。",
            constraints = {
                "SQLite 无需填写主机、端口和数据库名，连接 URL 填 jdbc:sqlite:/path/to/db",
                "其他数据库需后端已安装对应 JDBC 驱动",
                "密码和连接 URL 不得出现在日志或回复中"
            },
            readOnly = false)
    @PostMapping
    @RequirePermission(value = PermissionEnum.DATA_DATASOURCE_CREATE, secondFactorSensitive = true)
    public BooleanVo save(@Valid @CliOperationParam @RequestBody DatasourceDto request) {
        dataSourceService.save(request);
        return BooleanVo.TRUE;
    }

    @CliOperation(
            name = "datasource.update",
            description = "修改已有数据源连接配置；写入前需用户确认。",
            constraints = {
                "password、connectionUrl 留空或省略时保留原值。清除密码时省略 password 并传"
                        + " clearPassword=true；清除可选 URL 时省略 connectionUrl 并传"
                        + " clearConnectionUrl=true",
                "SQLite 连接 URL 填 jdbc:sqlite:/path/to/db；其他数据库需后端已安装对应 JDBC 驱动"
            },
            readOnly = false)
    @PutMapping("/{id}")
    @RequirePermission(value = PermissionEnum.DATA_DATASOURCE_UPDATE, secondFactorSensitive = true)
    public BooleanVo update(
            @PathVariable Integer id,
            @Valid @CliOperationParam @RequestBody DatasourceDto request) {
        dataSourceService.update(id, request);
        return BooleanVo.TRUE;
    }

    @DeleteMapping("/{id}")
    @RequirePermission(value = PermissionEnum.DATA_DATASOURCE_DELETE, secondFactorSensitive = true)
    public BooleanVo deleteById(@PathVariable Integer id) {
        dataSourceService.deleteById(id);
        return BooleanVo.TRUE;
    }

    @GetMapping("/status/{status}")
    @RequirePermission(PermissionEnum.DATA_DATASOURCE_READ)
    public ListVo<DatasourceVo> findByStatus(@PathVariable String status) {
        List<DatasourceVo> list =
                queries.findByStatus(status).stream().map(datasourceConverter::toVo).toList();
        return new ListVo<>(list);
    }

    @GetMapping("/type/{type}")
    @RequirePermission(PermissionEnum.DATA_DATASOURCE_READ)
    public ListVo<DatasourceVo> findByType(@PathVariable String type) {
        List<DatasourceVo> list =
                queries.findByType(type).stream().map(datasourceConverter::toVo).toList();
        return new ListVo<>(list);
    }

    @CliOperation(
            name = "datasource.activate",
            description = "启用数据源，使其可被问数和语义维护使用；需用户确认。",
            readOnly = false)
    @PutMapping("/{id}/activate")
    @RequirePermission(
            value = PermissionEnum.DATA_DATASOURCE_SET_STATUS,
            secondFactorSensitive = true)
    public BooleanVo activate(@PathVariable Integer id) {
        dataSourceService.updateStatus(id, Status.ACTIVE);
        return BooleanVo.TRUE;
    }

    @CliOperation(
            name = "datasource.deactivate",
            description = "停用数据源；停用后不可用于问数，需用户确认。",
            readOnly = false)
    @PutMapping("/{id}/deactivate")
    @RequirePermission(
            value = PermissionEnum.DATA_DATASOURCE_SET_STATUS,
            secondFactorSensitive = true)
    public BooleanVo deactivate(@PathVariable Integer id) {
        dataSourceService.updateStatus(id, Status.INACTIVE);
        return BooleanVo.TRUE;
    }

    @GetMapping("/options")
    @RequirePermission(
            value = {
                PermissionEnum.ANALYSIS_CHAT_USE,
                PermissionEnum.SEMANTIC_TABLE_READ,
                PermissionEnum.SEMANTIC_RELATION_READ,
                PermissionEnum.SEMANTIC_METRIC_READ
            },
            anyOf = true)
    public ListVo<DatasourceOptionVo> options() {
        var user = holder.checkAndGet();
        return new ListVo<>(
                datasourceOptions.options(user).stream()
                        .map(datasourceConverter::toOptionVo)
                        .toList());
    }

    @CliOperation(
            name = "datasource.test",
            description = "测试尚未保存的数据源连接配置，不写入数据库；结果不包含密码。",
            readOnly = true)
    @PostMapping("/test")
    @RequirePermission(PermissionEnum.DATA_DATASOURCE_CREATE)
    public DatasourceTestVo testConfiguration(
            @Valid @CliOperationParam @RequestBody DatasourceDto request) {
        return datasourceConverter.toVo(datasourceInspectionService.testConfiguration(request));
    }

    @CliOperation(
            name = "datasource.testExisting",
            description = "测试已保存数据源的当前连接状态，不修改配置。",
            readOnly = true)
    @PostMapping("/{id}/test")
    @RequirePermission(PermissionEnum.DATA_DATASOURCE_UPDATE)
    public DatasourceTestVo testConnection(@PathVariable Integer id) {
        return datasourceConverter.toVo(datasourceInspectionService.testConnection(id));
    }

    @CliOperation(
            name = "datasource.listPhysicalTables",
            description = "读取数据源物理表候选信息；新数据源同步前可先用 semantic.sync.candidates 查看候选表。",
            readOnly = true)
    @GetMapping("/{id}/physical-tables")
    @RequirePermission(PermissionEnum.DATA_DATASOURCE_UPDATE)
    public ListVo<PhysicalTableInfoVo> listPhysicalTables(@PathVariable Integer id) {
        return new ListVo<>(
                datasourceInspectionService.listPhysicalTables(id).stream()
                        .map(datasourceConverter::toVo)
                        .toList());
    }
}
