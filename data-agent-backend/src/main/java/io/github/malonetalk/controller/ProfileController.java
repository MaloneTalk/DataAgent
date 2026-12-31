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
import io.github.malonetalk.model.converter.UserConverter;
import io.github.malonetalk.model.dto.LocalLoginUpdateDto;
import io.github.malonetalk.model.dto.ProfileUpdateDto;
import io.github.malonetalk.model.holder.UserContextHolder;
import io.github.malonetalk.model.vo.UserInfoVo;
import io.github.malonetalk.service.permission.UserProfileService;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 当前登录用户的个人资料自助接口；目标用户只取认证上下文，不接受用户 ID 参数。 */
@RestController
@AllArgsConstructor
@RequestMapping("/api/profile")
public class ProfileController {

    private final UserProfileService userProfileService;
    private final UserContextHolder userContextHolder;
    private final UserConverter userConverter;

    @PutMapping
    @LoginRequired
    public UserInfoVo update(@Valid @RequestBody ProfileUpdateDto dto) {
        Integer userId = userContextHolder.checkAndGet().userId();
        return userConverter.toInfoVo(
                userProfileService.updateDisplayName(userId, dto.displayName()));
    }

    @PutMapping("/local-login")
    @LoginRequired
    public UserInfoVo updateLocalLogin(@Valid @RequestBody LocalLoginUpdateDto dto) {
        Integer userId = userContextHolder.checkAndGet().userId();
        return userConverter.toInfoVo(
                userProfileService.updateLocalLoginEnabled(
                        userId, Boolean.TRUE.equals(dto.enabled())));
    }
}
