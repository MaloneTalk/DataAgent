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

import io.github.malonetalk.model.bo.UserInfoBo;

/** 当前登录用户个人资料自助维护契约；只能修改自己的显示名与本地登录开关。 */
public interface UserProfileService {

    /** 更新当前用户的显示名并返回最新资料与权限，不修改角色、状态或密码。 */
    UserInfoBo updateDisplayName(Integer userId, String displayName);

    /** 切换当前用户的本地密码登录开关并返回最新资料；禁用时要求至少绑定一个启用平台的第三方身份，且不影响已有会话和 PAT。 */
    UserInfoBo updateLocalLoginEnabled(Integer userId, boolean enabled);
}
