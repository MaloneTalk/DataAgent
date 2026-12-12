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

import com.baomidou.mybatisplus.core.metadata.IPage;
import io.github.malonetalk.model.bo.SysUserBo;
import io.github.malonetalk.model.dto.BaseBatchQueryDto;
import io.github.malonetalk.model.dto.UserCreateDto;
import io.github.malonetalk.model.dto.UserUpdateDto;

/** 用户业务契约；实现与事务边界位于 impl 包。 */
public interface SysUserService {

    /** 在首次部署时创建初始管理员，已有管理员时沿用现有账号。 */
    SysUserBo bootstrapInitialAdmin(String initialPassword);

    /** 按用户名读取用户业务信息。 */
    SysUserBo findByUsername(String username);

    /** 根据分页条件读取业务记录。 */
    IPage<SysUserBo> page(BaseBatchQueryDto dto);

    /** 校验业务输入并创建用户记录。 */
    SysUserBo create(UserCreateDto dto);

    /** 校验业务约束并更新用户记录。 */
    SysUserBo update(Integer id, UserUpdateDto dto);

    /** 校验用户和角色后更新用户的角色归属。 */
    void assignRole(Integer id, Integer roleId);

    /** 校验旧密码并更新当前用户密码。 */
    void changePassword(Integer userId, String oldPassword, String newPassword);

    /** 按管理操作规则重置指定用户密码。 */
    void resetPassword(Integer id, String newPassword);

    /** 校验状态切换条件并更新启停状态。 */
    void updateStatus(Integer id, Integer status);
}
