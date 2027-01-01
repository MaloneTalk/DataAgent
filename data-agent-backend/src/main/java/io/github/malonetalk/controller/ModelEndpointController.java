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
import io.github.malonetalk.enums.Status;
import io.github.malonetalk.model.converter.ModelConfigConverter;
import io.github.malonetalk.model.dto.ModelEndpointRequest;
import io.github.malonetalk.model.vo.BooleanVo;
import io.github.malonetalk.model.vo.ListVo;
import io.github.malonetalk.model.vo.ModelEndpointOptionVo;
import io.github.malonetalk.model.vo.ModelEndpointResponse;
import io.github.malonetalk.service.model.ModelEndpointService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 管理员维护 baseUrl 白名单；普通用户只能读取启用项。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/model-endpoint")
public class ModelEndpointController {
    private final ModelEndpointService endpointService;
    private final ModelConfigConverter converter;

    @GetMapping
    @RequirePermission(PermissionEnum.SYS_MODEL_READ)
    public ListVo<ModelEndpointResponse> findAll() {
        return new ListVo<>(
                endpointService.findAll().stream().map(converter::toEndpointResponse).toList());
    }

    @GetMapping("/{id}")
    @RequirePermission(PermissionEnum.SYS_MODEL_READ)
    public ModelEndpointResponse findById(@PathVariable Integer id) {
        return converter.toEndpointResponse(endpointService.requireById(id));
    }

    @PostMapping
    @RequirePermission(value = PermissionEnum.SYS_MODEL_UPDATE, secondFactorSensitive = true)
    public ModelEndpointResponse create(@Valid @RequestBody ModelEndpointRequest request) {
        return converter.toEndpointResponse(endpointService.create(request));
    }

    @PutMapping("/{id}")
    @RequirePermission(value = PermissionEnum.SYS_MODEL_UPDATE, secondFactorSensitive = true)
    public ModelEndpointResponse update(
            @PathVariable Integer id, @Valid @RequestBody ModelEndpointRequest request) {
        return converter.toEndpointResponse(endpointService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @RequirePermission(value = PermissionEnum.SYS_MODEL_UPDATE, secondFactorSensitive = true)
    public BooleanVo delete(@PathVariable Integer id) {
        endpointService.deleteById(id);
        return BooleanVo.TRUE;
    }

    @PutMapping("/{id}/enable")
    @RequirePermission(value = PermissionEnum.SYS_MODEL_SET_STATUS, secondFactorSensitive = true)
    public BooleanVo enable(@PathVariable Integer id) {
        endpointService.updateStatus(id, Status.ACTIVE);
        return BooleanVo.TRUE;
    }

    @PutMapping("/{id}/disable")
    @RequirePermission(value = PermissionEnum.SYS_MODEL_SET_STATUS, secondFactorSensitive = true)
    public BooleanVo disable(@PathVariable Integer id) {
        endpointService.updateStatus(id, Status.INACTIVE);
        return BooleanVo.TRUE;
    }

    @GetMapping("/options")
    @RequirePermission(PermissionEnum.ANALYSIS_CHAT_USE)
    public ListVo<ModelEndpointOptionVo> options() {
        return new ListVo<>(
                endpointService.findEnabled().stream().map(converter::toEndpointOption).toList());
    }
}
