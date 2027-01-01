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

import com.baomidou.mybatisplus.core.metadata.IPage;
import io.github.malonetalk.annotation.RequirePermission;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.model.converter.BatchQueryConverter;
import io.github.malonetalk.model.converter.InviteCodeConverter;
import io.github.malonetalk.model.dto.InviteCodeCreateDto;
import io.github.malonetalk.model.dto.InviteCodePageQuery;
import io.github.malonetalk.model.holder.UserContextHolder;
import io.github.malonetalk.model.vo.BatchQueryVo;
import io.github.malonetalk.model.vo.BooleanVo;
import io.github.malonetalk.model.vo.InviteCodeVo;
import io.github.malonetalk.service.permission.InviteCodeService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.AllArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 邀请码管理：只读列表与创建、启停操作权限分离。 */
@RestController
@AllArgsConstructor
@RequestMapping("/api/sys/invite-code")
@Validated
public class SysInviteCodeController {

    private final InviteCodeService inviteCodeService;
    private final InviteCodeConverter converter;
    private final UserContextHolder holder;

    @GetMapping
    @RequirePermission(PermissionEnum.SYS_INVITE_READ)
    public BatchQueryVo<InviteCodeVo> list(@Valid InviteCodePageQuery query) {
        IPage<InviteCodeVo> page = inviteCodeService.page(query).convert(converter::toVo);
        return BatchQueryConverter.toVo(page);
    }

    @PostMapping
    @RequirePermission(value = PermissionEnum.SYS_INVITE_MANAGE, secondFactorSensitive = true)
    public InviteCodeVo create(@Valid @RequestBody InviteCodeCreateDto dto) {
        return converter.toVo(inviteCodeService.create(holder.checkAndGet(), dto));
    }

    @PutMapping("/{id}/status")
    @RequirePermission(value = PermissionEnum.SYS_INVITE_MANAGE, secondFactorSensitive = true)
    public BooleanVo updateStatus(
            @PathVariable Integer id, @RequestParam @Min(0) @Max(1) Integer status) {
        inviteCodeService.updateStatus(holder.checkAndGet(), id, status);
        return BooleanVo.TRUE;
    }
}
