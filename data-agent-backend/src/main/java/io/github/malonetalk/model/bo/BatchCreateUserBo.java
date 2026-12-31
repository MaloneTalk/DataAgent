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
package io.github.malonetalk.model.bo;

import java.util.List;

/** 已解析模式枚举的批量创建用户业务请求；字段含义与传输 DTO 对应。 */
public record BatchCreateUserBo(
        Integer roleId,
        UsernameMode usernameMode,
        String usernamePrefix,
        Integer count,
        String displayNamePrefix,
        List<Account> accounts,
        PasswordMode passwordMode,
        String password,
        String passwordPrefix) {

    public enum UsernameMode {
        GENERATED,
        LIST
    }

    public enum PasswordMode {
        UNIFORM,
        PREFIX
    }

    public record Account(String username, String displayName) {}
}
