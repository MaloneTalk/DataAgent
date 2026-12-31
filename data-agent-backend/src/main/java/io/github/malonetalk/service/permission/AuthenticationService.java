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
package io.github.malonetalk.service.permission;

import io.github.malonetalk.model.bo.LoginBo;
import io.github.malonetalk.model.bo.SysUserBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.bo.UserInfoBo;
import io.github.malonetalk.model.dto.RegisterDto;
import io.github.malonetalk.model.dto.SetupAdminDto;

/** 用户认证业务契约；实现与事务边界位于 impl 包。 */
public interface AuthenticationService {

    /** 校验登录限流、本地账号密码及启用状态，返回 JWT 和当前功能权限；成功时记录 userId、IP、UA。 */
    LoginBo login(String username, String password, String clientIp, String userAgent);

    /** 为已完成第三方身份绑定校验的本地账号签发 JWT，校验启用状态并记录 userId、平台、IP、UA；不改动密码与 tokenVersion。 */
    LoginBo loginByThirdParty(Integer userId, String provider, String clientIp, String userAgent);

    /** 系统没有任何用户时创建第一个超级管理员；已有用户时拒绝再次初始化。 */
    SysUserBo setupInitialAdmin(SetupAdminDto dto);

    /** 使用有效邀请码创建指定角色的启用本地账号并占用一次邀请码次数；不签发 token，任一步失败时整体回滚。 */
    SysUserBo register(RegisterDto dto);

    /** 为已认证的用户上下文加载当前有效功能权限，返回个人资料；权限从角色授权实时读取。 */
    UserInfoBo userInfo(UserContextBo user);
}
