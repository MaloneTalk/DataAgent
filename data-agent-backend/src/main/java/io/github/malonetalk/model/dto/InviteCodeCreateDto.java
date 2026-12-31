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
package io.github.malonetalk.model.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

/** 管理员为指定角色创建邀请码；maxUses 为 0 表示不限使用次数，expiryDays 为 0 表示不过期。 */
public record InviteCodeCreateDto(
        @NotNull @Positive(message = "roleId 必须大于 0") Integer roleId,
        @NotNull @PositiveOrZero(message = "maxUses 不能为负") Integer maxUses,
        @NotNull(message = "expiryDays 不能为空")
                @Min(value = 0, message = "expiryDays 不能为负")
                @Max(value = 3650, message = "expiryDays 不能超过 3650 天")
                Integer expiryDays) {}
