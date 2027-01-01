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

import com.baomidou.mybatisplus.core.metadata.IPage;
import io.github.malonetalk.model.bo.BatchCreatedUserBo;
import io.github.malonetalk.model.bo.SysUserBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.dto.BatchCreateUserDto;
import io.github.malonetalk.model.dto.UserCreateDto;
import io.github.malonetalk.model.dto.UserPageQuery;
import io.github.malonetalk.model.dto.UserUpdateDto;
import java.util.List;

/** 用户业务契约；实现与事务边界位于 impl 包。 */
public interface SysUserService {

    /** 判断系统是否已有用户；已有用户后不允许再次通过初始化接口创建超级管理员。 */
    boolean initialized();

    /** 仅在系统没有任何用户时创建本地超级管理员；已有用户时抛出已完成初始化错误。 */
    SysUserBo createInitialSuperAdmin(String username, String password, String displayName);

    /** 按用户名读取本地账号，供本地登录校验使用；不存在时返回 null，不在此处校验密码或启停状态。 */
    SysUserBo findByUsername(String username);

    /** 按用户 ID 读取登录所需账号信息，供已完成第三方身份校验的登录流程使用；不存在时返回 null，不在此处校验启停状态。 */
    SysUserBo findById(Integer userId);

    /** 按用户 ID 排序分页读取用户业务信息，可选按启停状态筛选；未指定页码和大小时使用第 1 页、每页 20 条，入口负责用户管理读取权限。 */
    IPage<SysUserBo> page(UserPageQuery query);

    /** 校验本地用户名唯一并保存密码哈希，创建启用账号；分配非零角色时要求 actor 具有角色分配权限且角色存在。 */
    SysUserBo create(UserContextBo actor, UserCreateDto dto);

    /** 按用户名和密码策略批量创建指定角色的启用本地账号，返回一次性明文初始密码；复用创建权限并在分配角色时校验角色分配权限。 */
    List<BatchCreatedUserBo> batchCreate(UserContextBo actor, BatchCreateUserDto dto);

    /** 为已通过邀请码校验并锁定角色的公开注册流程创建启用本地账号，不校验操作者权限，但要求用户名唯一且角色存在。 */
    SysUserBo createRegisteredUser(
            Integer roleId, String username, String password, String displayName);

    /** 更新指定用户的显示名称并返回用户信息；普通操作者不能修改超级管理员，账号和密码不由此方法变更。 */
    SysUserBo update(UserContextBo actor, Integer id, UserUpdateDto dto);

    /** 要求 actor 具有角色分配权限，锁定目标角色后更新用户角色并记录操作者；roleId 为 0 表示取消角色，普通操作者不能修改超级管理员。 */
    void assignRole(UserContextBo actor, Integer id, Integer roleId);

    /** 验证指定用户的旧密码后替换为新密码哈希；调用入口必须将 userId 绑定为当前登录用户。 */
    void changePassword(Integer userId, String oldPassword, String newPassword);

    /** 校验指定用户的当前密码哈希；不改变会话版本，也不要求本地登录开关处于开启状态。 */
    void verifyCurrentPassword(Integer userId, String password);

    /** 为账号重置密码，无需旧密码；入口负责重置权限，服务拒绝缺少密码哈希的账号及普通操作者对超级管理员的修改。 */
    void resetPassword(UserContextBo actor, Integer id, String newPassword);

    /** 将指定用户的状态更新为入口已校验的启停值；普通操作者不能修改超级管理员，入口负责用户状态管理权限。 */
    void updateStatus(UserContextBo actor, Integer id, Integer status);

    /** 管理员启停指定用户的本地密码登录；禁用时要求至少绑定一个启用平台的第三方身份，并拒绝普通操作者修改超级管理员。 */
    SysUserBo updateLocalLoginEnabled(UserContextBo actor, Integer id, boolean enabled);

    /** 批量更新用户启停状态并忽略已达到目标状态的用户，返回实际更新数量；用户不存在或普通操作者修改超级管理员时拒绝。 */
    int batchUpdateStatus(UserContextBo actor, List<Integer> ids, Integer status);
}
