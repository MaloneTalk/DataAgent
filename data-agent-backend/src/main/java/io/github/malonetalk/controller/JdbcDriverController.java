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
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.converter.JdbcDriverConverter;
import io.github.malonetalk.model.dto.JdbcDriverClassDto;
import io.github.malonetalk.model.dto.JdbcDriverDto;
import io.github.malonetalk.model.vo.BooleanVo;
import io.github.malonetalk.model.vo.JdbcDriverVo;
import io.github.malonetalk.model.vo.ListVo;
import io.github.malonetalk.properties.JdbcDriverProperties;
import io.github.malonetalk.service.datasource.JdbcDriverQueryService;
import io.github.malonetalk.service.datasource.JdbcDriverService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/jdbc-driver")
public class JdbcDriverController {

    private final JdbcDriverQueryService queries;
    private final JdbcDriverService driverService;
    private final JdbcDriverConverter converter;
    private final JdbcDriverProperties properties;

    @CliOperation(
            name = "datasource.driver.list",
            description = "列出配置的内置 JDBC 驱动和已安装的 JDBC 驱动，以及磁盘占用、数据源使用数量。",
            readOnly = true)
    @GetMapping
    @RequirePermission(PermissionEnum.JDBC_DRIVER_READ)
    public ListVo<JdbcDriverVo> findAll() {
        return new ListVo<>(queries.findAll().stream().map(converter::toVo).toList());
    }

    @CliOperation(
            name = "datasource.driver.get",
            description = "按驱动 ID 读取 JDBC 驱动详情、候选驱动类及依赖清单。",
            readOnly = true)
    @GetMapping("/{id}")
    @RequirePermission(PermissionEnum.JDBC_DRIVER_READ)
    public JdbcDriverVo findById(@PathVariable Integer id) {
        return converter.toVo(queries.requireById(id));
    }

    @GetMapping("/runtime-extension")
    @RequirePermission(PermissionEnum.JDBC_DRIVER_READ)
    public BooleanVo runtimeExtension() {
        return new BooleanVo(properties.isRuntimeExtensionEnabled());
    }

    @CliOperation(
            name = "datasource.driver.install",
            description =
                    "提交 JDBC 驱动异步安装任务；立即返回 INSTALLING 记录，使用 datasource.driver.get 轮询直至"
                            + " READY、PENDING_CONFIRM 或 FAILED。",
            constraints = {
                "Maven 坐标格式为 groupId:artifactId:version，不支持版本范围或 SNAPSHOT",
                "同一坐标含多个 java.sql.Driver 时可通过可选 driverClassName 选择或追加驱动类，已下载依赖会被复用",
                "坐标解析后无 java.sql.Driver 实现或仓库中不存在该坐标时状态变为 FAILED 并清理文件"
            },
            readOnly = false)
    @PostMapping
    @RequirePermission(value = PermissionEnum.JDBC_DRIVER_MANAGE, secondFactorSensitive = true)
    public JdbcDriverVo install(@Valid @CliOperationParam @RequestBody JdbcDriverDto request) {
        requireRuntimeExtensionEnabled();
        return converter.toVo(driverService.install(request));
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @RequirePermission(value = PermissionEnum.JDBC_DRIVER_UPLOAD, secondFactorSensitive = true)
    public JdbcDriverVo upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String description) {
        requireRuntimeExtensionEnabled();
        return converter.toVo(driverService.upload(file, name, description));
    }

    @CliOperation(
            name = "datasource.driver.confirmClass",
            description = "为包含多个候选驱动类的 JDBC 驱动选择并验证 java.sql.Driver 实现类；写入前需用户确认。",
            constraints = {
                "驱动状态必须为 PENDING_CONFIRM，driverClassName 必须属于候选驱动类列表",
                "确认成功后驱动状态变为 READY"
            },
            readOnly = false)
    @PutMapping("/{id}/driver-class")
    @RequirePermission(value = PermissionEnum.JDBC_DRIVER_MANAGE, secondFactorSensitive = true)
    public JdbcDriverVo confirmDriverClass(
            @PathVariable Integer id,
            @Valid @CliOperationParam @RequestBody JdbcDriverClassDto request) {
        requireRuntimeExtensionEnabled();
        return converter.toVo(driverService.confirmDriverClass(id, request));
    }

    @CliOperation(
            name = "datasource.driver.delete",
            description = "删除未被数据源引用的 JDBC 驱动并清理驱动文件及类加载器；写入前需用户确认。",
            constraints = {"仍被数据源引用的驱动不能删除", "内置驱动为配置的虚拟记录，不能通过该接口删除"},
            readOnly = false)
    @DeleteMapping("/{id}")
    @RequirePermission(value = PermissionEnum.JDBC_DRIVER_MANAGE, secondFactorSensitive = true)
    public BooleanVo deleteById(@PathVariable Integer id) {
        driverService.deleteById(id);
        return BooleanVo.TRUE;
    }

    private void requireRuntimeExtensionEnabled() {
        if (!properties.isRuntimeExtensionEnabled()) {
            throw BusinessErrorBuilder.forType(ErrorType.JDBC_DRIVER_RUNTIME_EXTENSION_DISABLED)
                    .message("当前部署已禁用 JDBC 驱动运行时扩展，仅可使用内置驱动")
                    .toException();
        }
    }
}
