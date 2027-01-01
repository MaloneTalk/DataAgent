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
import io.github.malonetalk.model.converter.ThirdPartyAuthProviderConverter;
import io.github.malonetalk.model.dto.ThirdPartyAuthProviderRequest;
import io.github.malonetalk.model.vo.BooleanVo;
import io.github.malonetalk.model.vo.ListVo;
import io.github.malonetalk.model.vo.ScalarVo;
import io.github.malonetalk.model.vo.ThirdPartyAuthProviderVo;
import io.github.malonetalk.service.permission.ThirdPartyAuthProviderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 管理员维护标准 OAuth2 第三方登录平台配置。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/sys/third-party-auth")
public class ThirdPartyAuthProviderController {

    private final ThirdPartyAuthProviderService providerService;
    private final ThirdPartyAuthProviderConverter converter;

    @GetMapping
    @RequirePermission(PermissionEnum.SYS_THIRD_PARTY_AUTH_READ)
    public ListVo<ThirdPartyAuthProviderVo> findAll() {
        return new ListVo<>(providerService.findAll().stream().map(converter::toVo).toList());
    }

    @GetMapping("/{id}")
    @RequirePermission(PermissionEnum.SYS_THIRD_PARTY_AUTH_READ)
    public ThirdPartyAuthProviderVo findById(@PathVariable Integer id) {
        return converter.toVo(providerService.requireById(id));
    }

    @GetMapping("/callback-url")
    @RequirePermission(PermissionEnum.SYS_THIRD_PARTY_AUTH_READ)
    public ScalarVo<String> previewCallbackUrl(@RequestParam String code) {
        return new ScalarVo<>(providerService.previewCallbackUrl(code));
    }

    @PostMapping
    @RequirePermission(
            value = PermissionEnum.SYS_THIRD_PARTY_AUTH_MANAGE,
            secondFactorSensitive = true)
    public ThirdPartyAuthProviderVo create(
            @Valid @RequestBody ThirdPartyAuthProviderRequest request) {
        return converter.toVo(providerService.create(request));
    }

    @PutMapping("/{id}")
    @RequirePermission(
            value = PermissionEnum.SYS_THIRD_PARTY_AUTH_MANAGE,
            secondFactorSensitive = true)
    public ThirdPartyAuthProviderVo update(
            @PathVariable Integer id, @Valid @RequestBody ThirdPartyAuthProviderRequest request) {
        return converter.toVo(providerService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @RequirePermission(
            value = PermissionEnum.SYS_THIRD_PARTY_AUTH_MANAGE,
            secondFactorSensitive = true)
    public BooleanVo delete(@PathVariable Integer id) {
        providerService.deleteById(id);
        return BooleanVo.TRUE;
    }

    @PutMapping("/{id}/enable")
    @RequirePermission(
            value = PermissionEnum.SYS_THIRD_PARTY_AUTH_MANAGE,
            secondFactorSensitive = true)
    public BooleanVo enable(@PathVariable Integer id) {
        providerService.updateStatus(id, Status.ACTIVE);
        return BooleanVo.TRUE;
    }

    @PutMapping("/{id}/disable")
    @RequirePermission(
            value = PermissionEnum.SYS_THIRD_PARTY_AUTH_MANAGE,
            secondFactorSensitive = true)
    public BooleanVo disable(@PathVariable Integer id) {
        providerService.updateStatus(id, Status.INACTIVE);
        return BooleanVo.TRUE;
    }
}
