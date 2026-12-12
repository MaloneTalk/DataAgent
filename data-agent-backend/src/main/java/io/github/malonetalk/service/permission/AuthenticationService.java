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
package io.github.malonetalk.service.permission;

import io.github.malonetalk.model.bo.LoginBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.bo.UserInfoBo;

/** 用户认证业务契约；实现与事务边界位于 impl 包。 */
public interface AuthenticationService {

    /** 校验账号、密码和用户状态，签发登录凭据。 */
    LoginBo login(String username, String password);

    /** 组合当前用户资料、角色和有效权限。 */
    UserInfoBo userInfo(UserContextBo user);
}
