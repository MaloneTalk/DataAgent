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

import io.github.malonetalk.annotation.LoginRequired;
import io.github.malonetalk.annotation.RequirePermission;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.enums.Status;
import io.github.malonetalk.model.converter.ModelConfigConverter;
import io.github.malonetalk.model.dto.ModelConfigRequest;
import io.github.malonetalk.model.dto.ModelConfigTestRequest;
import io.github.malonetalk.model.holder.UserContextHolder;
import io.github.malonetalk.model.vo.AvailableModelVo;
import io.github.malonetalk.model.vo.BooleanVo;
import io.github.malonetalk.model.vo.ListVo;
import io.github.malonetalk.model.vo.ModelConfigResponse;
import io.github.malonetalk.model.vo.ModelProviderVo;
import io.github.malonetalk.model.vo.ModelTestResultVo;
import io.github.malonetalk.service.model.ModelConfigService;
import io.github.malonetalk.spi.model.ModelFactory;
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

/** 模型配置入口：全局配置受固定权限保护，私有配置按当前用户所有权隔离。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/model-config")
public class ModelConfigController {
    private final ModelConfigService configService;
    private final ModelFactory modelFactory;
    private final ModelConfigConverter converter;
    private final UserContextHolder users;

    @GetMapping("/shared")
    @RequirePermission(PermissionEnum.SYS_MODEL_READ)
    public ListVo<ModelConfigResponse> listShared() {
        return new ListVo<>(
                configService.listShared().stream().map(converter::toConfigResponse).toList());
    }

    @GetMapping("/shared/{id}")
    @RequirePermission(PermissionEnum.SYS_MODEL_READ)
    public ModelConfigResponse getShared(@PathVariable Integer id) {
        return converter.toConfigResponse(configService.requireSharedById(id));
    }

    @PostMapping("/shared")
    @RequirePermission(value = PermissionEnum.SYS_MODEL_UPDATE, secondFactorSensitive = true)
    public ModelConfigResponse createShared(@Valid @RequestBody ModelConfigRequest request) {
        return converter.toConfigResponse(configService.createShared(request));
    }

    @PutMapping("/shared/{id}")
    @RequirePermission(value = PermissionEnum.SYS_MODEL_UPDATE, secondFactorSensitive = true)
    public ModelConfigResponse updateShared(
            @PathVariable Integer id, @Valid @RequestBody ModelConfigRequest request) {
        return converter.toConfigResponse(configService.updateShared(id, request));
    }

    @DeleteMapping("/shared/{id}")
    @RequirePermission(value = PermissionEnum.SYS_MODEL_UPDATE, secondFactorSensitive = true)
    public BooleanVo deleteShared(@PathVariable Integer id) {
        configService.deleteShared(id);
        return BooleanVo.TRUE;
    }

    @PutMapping("/shared/{id}/enable")
    @RequirePermission(value = PermissionEnum.SYS_MODEL_SET_STATUS, secondFactorSensitive = true)
    public BooleanVo enableShared(@PathVariable Integer id) {
        configService.updateSharedStatus(id, Status.ACTIVE);
        return BooleanVo.TRUE;
    }

    @PutMapping("/shared/{id}/disable")
    @RequirePermission(value = PermissionEnum.SYS_MODEL_SET_STATUS, secondFactorSensitive = true)
    public BooleanVo disableShared(@PathVariable Integer id) {
        configService.updateSharedStatus(id, Status.INACTIVE);
        return BooleanVo.TRUE;
    }

    @PostMapping("/shared/test")
    @RequirePermission(PermissionEnum.SYS_MODEL_UPDATE)
    public ModelTestResultVo testShared(@Valid @RequestBody ModelConfigTestRequest request) {
        return converter.toTestResultVo(configService.testShared(request));
    }

    @GetMapping("/mine")
    @RequirePermission(PermissionEnum.ANALYSIS_CHAT_USE)
    public ListVo<ModelConfigResponse> listMine() {
        return new ListVo<>(
                configService.listMine(users.checkAndGet().userId()).stream()
                        .map(converter::toConfigResponse)
                        .toList());
    }

    @PostMapping("/mine")
    @RequirePermission(value = PermissionEnum.ANALYSIS_CHAT_USE, secondFactorSensitive = true)
    public ModelConfigResponse createMine(@Valid @RequestBody ModelConfigRequest request) {
        return converter.toConfigResponse(
                configService.createMine(users.checkAndGet().userId(), request));
    }

    @PutMapping("/mine/{id}")
    @RequirePermission(value = PermissionEnum.ANALYSIS_CHAT_USE, secondFactorSensitive = true)
    public ModelConfigResponse updateMine(
            @PathVariable Integer id, @Valid @RequestBody ModelConfigRequest request) {
        return converter.toConfigResponse(
                configService.updateMine(users.checkAndGet().userId(), id, request));
    }

    @DeleteMapping("/mine/{id}")
    @RequirePermission(value = PermissionEnum.ANALYSIS_CHAT_USE, secondFactorSensitive = true)
    public BooleanVo deleteMine(@PathVariable Integer id) {
        configService.deleteMine(users.checkAndGet().userId(), id);
        return BooleanVo.TRUE;
    }

    @PutMapping("/mine/{id}/enable")
    @RequirePermission(value = PermissionEnum.ANALYSIS_CHAT_USE, secondFactorSensitive = true)
    public BooleanVo enableMine(@PathVariable Integer id) {
        configService.updateMineStatus(users.checkAndGet().userId(), id, Status.ACTIVE);
        return BooleanVo.TRUE;
    }

    @PutMapping("/mine/{id}/disable")
    @RequirePermission(value = PermissionEnum.ANALYSIS_CHAT_USE, secondFactorSensitive = true)
    public BooleanVo disableMine(@PathVariable Integer id) {
        configService.updateMineStatus(users.checkAndGet().userId(), id, Status.INACTIVE);
        return BooleanVo.TRUE;
    }

    @PostMapping("/mine/test")
    @RequirePermission(PermissionEnum.ANALYSIS_CHAT_USE)
    public ModelTestResultVo testMine(@Valid @RequestBody ModelConfigTestRequest request) {
        return converter.toTestResultVo(
                configService.testMine(users.checkAndGet().userId(), request));
    }

    @GetMapping("/available")
    @RequirePermission(PermissionEnum.ANALYSIS_CHAT_USE)
    public ListVo<AvailableModelVo> available() {
        return new ListVo<>(
                configService.listAvailable(users.checkAndGet().userId()).stream()
                        .map(converter::toAvailableVo)
                        .toList());
    }

    @GetMapping("/providers")
    @LoginRequired
    public ListVo<ModelProviderVo> providers() {
        return new ListVo<>(
                modelFactory.providers().stream().map(converter::toProviderVo).toList());
    }
}
