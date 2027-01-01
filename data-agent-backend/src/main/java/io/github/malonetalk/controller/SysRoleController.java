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

import io.github.malonetalk.annotation.RequirePermission;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.model.converter.BatchQueryConverter;
import io.github.malonetalk.model.converter.RoleConverter;
import io.github.malonetalk.model.dto.BaseBatchQueryDto;
import io.github.malonetalk.model.dto.RoleCapabilitiesDto;
import io.github.malonetalk.model.dto.RoleDataScopeDto;
import io.github.malonetalk.model.dto.RoleRequest;
import io.github.malonetalk.model.dto.SaveColumnPermissionRequest;
import io.github.malonetalk.model.dto.SaveTablePermissionRequest;
import io.github.malonetalk.model.holder.UserContextHolder;
import io.github.malonetalk.model.vo.BatchQueryVo;
import io.github.malonetalk.model.vo.ColumnPermissionResponse;
import io.github.malonetalk.model.vo.ListVo;
import io.github.malonetalk.model.vo.RoleCapabilityLogVo;
import io.github.malonetalk.model.vo.RoleDataScopeVo;
import io.github.malonetalk.model.vo.RoleResponse;
import io.github.malonetalk.model.vo.ScalarVo;
import io.github.malonetalk.model.vo.TablePermissionResponse;
import io.github.malonetalk.service.permission.RolePermissionService;
import io.github.malonetalk.service.permission.SysRoleService;
import jakarta.validation.Valid;
import java.util.Set;
import lombok.AllArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@AllArgsConstructor
@RequestMapping("/api/sys/role")
@Validated
public class SysRoleController {

    private final SysRoleService sysRoleService;
    private final RoleConverter converter;
    private final RolePermissionService permissions;
    private final UserContextHolder holder;

    @GetMapping
    @RequirePermission(
            value = {PermissionEnum.SYS_ROLE_READ, PermissionEnum.SYS_USER_ASSIGN_ROLE},
            anyOf = true)
    public ListVo<RoleResponse> listAll() {
        return new ListVo<>(sysRoleService.listAll().stream().map(converter::toVo).toList());
    }

    @PostMapping
    @RequirePermission(value = PermissionEnum.SYS_ROLE_CREATE, secondFactorSensitive = true)
    public RoleResponse create(@Valid @RequestBody RoleRequest request) {
        return converter.toVo(sysRoleService.create(request));
    }

    @PostMapping("/{sourceRoleId}/copy")
    @RequirePermission(
            value = {PermissionEnum.SYS_ROLE_CREATE, PermissionEnum.SYS_ROLE_GRANT},
            secondFactorSensitive = true)
    public RoleResponse copy(
            @PathVariable Integer sourceRoleId, @Valid @RequestBody RoleRequest request) {
        return converter.toVo(sysRoleService.copy(holder.checkAndGet(), sourceRoleId, request));
    }

    @PutMapping("/{id}")
    @RequirePermission(value = PermissionEnum.SYS_ROLE_UPDATE, secondFactorSensitive = true)
    public RoleResponse update(@PathVariable Integer id, @Valid @RequestBody RoleRequest request) {
        return converter.toVo(sysRoleService.update(id, request));
    }

    /** 删除前统计启用中的邀请码数量，供前端询问管理员是否一并禁用。 */
    @GetMapping("/{id}/active-invite-count")
    @RequirePermission(PermissionEnum.SYS_ROLE_DELETE)
    public ScalarVo<Long> activeInviteCount(@PathVariable Integer id) {
        return new ScalarVo<>(sysRoleService.countActiveInviteCodes(id));
    }

    @DeleteMapping("/{id}")
    @RequirePermission(value = PermissionEnum.SYS_ROLE_DELETE, secondFactorSensitive = true)
    public ScalarVo<Void> delete(
            @PathVariable Integer id,
            @RequestParam(defaultValue = "false") boolean disableInviteCodes) {
        sysRoleService.delete(id, disableInviteCodes);
        return new ScalarVo<>(null);
    }

    @GetMapping("/{roleId}/permissions")
    @RequirePermission(PermissionEnum.SYS_ROLE_READ)
    public ListVo<TablePermissionResponse> getPermissions(@PathVariable Integer roleId) {
        return new ListVo<>(
                permissions.getPermissions(roleId).stream().map(converter::toVo).toList());
    }

    @PutMapping("/{roleId}/permissions")
    @RequirePermission(value = PermissionEnum.SYS_ROLE_GRANT, secondFactorSensitive = true)
    public ScalarVo<Void> savePermissions(
            @PathVariable Integer roleId, @Valid @RequestBody SaveTablePermissionRequest request) {
        permissions.savePermissions(holder.checkAndGet(), roleId, request);
        return new ScalarVo<>(null);
    }

    @PutMapping("/{roleId}/columns")
    @RequirePermission(value = PermissionEnum.SYS_ROLE_GRANT, secondFactorSensitive = true)
    public ScalarVo<Void> saveColumnPermissions(
            @PathVariable Integer roleId, @Valid @RequestBody SaveColumnPermissionRequest request) {
        permissions.saveColumnPermissions(holder.checkAndGet(), roleId, request);
        return new ScalarVo<>(null);
    }

    @GetMapping("/{roleId}/data-scope")
    @RequirePermission(PermissionEnum.SYS_ROLE_GRANT)
    public RoleDataScopeVo dataScope(
            @PathVariable Integer roleId, @RequestParam Integer datasourceId) {
        return converter.toVo(permissions.getDataScope(holder.checkAndGet(), roleId, datasourceId));
    }

    @PutMapping("/{roleId}/data-scope")
    @RequirePermission(value = PermissionEnum.SYS_ROLE_GRANT, secondFactorSensitive = true)
    public ScalarVo<Void> saveDataScope(
            @PathVariable Integer roleId, @Valid @RequestBody RoleDataScopeDto request) {
        permissions.saveDataScope(holder.checkAndGet(), roleId, request);
        return new ScalarVo<>(null);
    }

    @GetMapping("/{roleId}/columns")
    @RequirePermission(PermissionEnum.SYS_ROLE_READ)
    public ListVo<ColumnPermissionResponse> getColumnPermissions(
            @PathVariable Integer roleId, @RequestParam Integer datasourceId) {
        return new ListVo<>(
                permissions.getColumnPermissions(roleId, datasourceId).stream()
                        .map(converter::toVo)
                        .toList());
    }

    @RequirePermission(PermissionEnum.SYS_ROLE_READ)
    @GetMapping("/{id}/capabilities")
    public ScalarVo<Set<String>> getCapabilities(@PathVariable Integer id) {
        return new ScalarVo<>(permissions.getCapabilities(id));
    }

    @RequirePermission(value = PermissionEnum.SYS_ROLE_GRANT, secondFactorSensitive = true)
    @PutMapping("/{id}/capabilities")
    public ScalarVo<Void> saveCapabilities(
            @PathVariable Integer id, @Valid @RequestBody RoleCapabilitiesDto dto) {
        permissions.saveCapabilities(holder.checkAndGet(), id, dto.codes());
        return new ScalarVo<>(null);
    }

    @RequirePermission(PermissionEnum.SYS_ROLE_READ)
    @GetMapping("/{id}/capability-logs")
    public BatchQueryVo<RoleCapabilityLogVo> getCapabilityLogs(
            @PathVariable Integer id, @Valid BaseBatchQueryDto query) {
        return BatchQueryConverter.toVo(permissions.getCapabilityLogs(id, query), converter::toVo);
    }
}
