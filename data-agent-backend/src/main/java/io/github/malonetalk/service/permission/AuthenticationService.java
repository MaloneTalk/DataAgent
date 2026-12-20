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
import io.github.malonetalk.model.bo.SysUserBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.bo.UserInfoBo;
import io.github.malonetalk.model.dto.RegisterDto;

/** 用户认证业务契约；实现与事务边界位于 impl 包。 */
public interface AuthenticationService {

    /** 校验本地账号密码及启用状态，返回 JWT 和包含当前功能权限的用户资料；凭据错误时拒绝登录。 */
    LoginBo login(String username, String password);

    /** 使用有效邀请码创建指定角色的启用本地账号并占用一次邀请码次数；不签发 token，任一步失败时整体回滚。 */
    SysUserBo register(RegisterDto dto);

    /** 为已认证的用户上下文加载当前有效功能权限，返回个人资料；权限从角色授权实时读取。 */
    UserInfoBo userInfo(UserContextBo user);
}
