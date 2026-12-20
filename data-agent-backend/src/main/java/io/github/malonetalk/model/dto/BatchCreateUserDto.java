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
package io.github.malonetalk.model.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.List;

/** 批量创建用户：用户名支持前缀生成或显式账号列表，密码支持统一指定或前缀加随机后缀。 */
public record BatchCreateUserDto(
        @NotNull @PositiveOrZero(message = "roleId 不能为负") Integer roleId,
        @NotNull(message = "usernameMode 不能为空") UsernameMode usernameMode,
        @Size(max = 64, message = "usernamePrefix 不能超过 64 字") String usernamePrefix,
        @Min(value = 1, message = "count 至少为 1") @Max(value = 100, message = "count 不能超过 100")
                Integer count,
        @Size(max = 64, message = "displayNamePrefix 不能超过 64 字") String displayNamePrefix,
        @Valid List<@Valid Account> accounts,
        @NotNull(message = "passwordMode 不能为空") PasswordMode passwordMode,
        String password,
        @Size(max = 64, message = "passwordPrefix 不能超过 64 字") String passwordPrefix) {

    public enum UsernameMode {
        GENERATED,
        LIST
    }

    public enum PasswordMode {
        UNIFORM,
        PREFIX
    }

    /** 显式账号项；displayName 为空时使用 username。 */
    public record Account(
            @NotBlank(message = "username 不能为空") @Size(max = 64, message = "username 不能超过 64 字")
                    String username,
            @Size(max = 64, message = "displayName 不能超过 64 字") String displayName) {}
}
