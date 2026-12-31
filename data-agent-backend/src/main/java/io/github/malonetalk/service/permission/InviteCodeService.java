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
import io.github.malonetalk.model.bo.InviteCodeBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.dto.InviteCodeCreateDto;
import io.github.malonetalk.model.dto.InviteCodePageQuery;

/** 注册邀请码业务契约；实现与事务边界位于 impl 包。 */
public interface InviteCodeService {

    /** 按筛选条件分页读取邀请码及其当前角色名称，默认按创建倒序；入口负责邀请码只读权限。 */
    IPage<InviteCodeBo> page(InviteCodePageQuery query);

    /** 要求邀请码管理和角色分配权限，为存在的角色创建随机明文邀请码，返回包含编码的业务信息。 */
    InviteCodeBo create(UserContextBo actor, InviteCodeCreateDto dto);

    /** 启用邀请码时校验角色分配权限且角色仍存在，禁用只要求邀请码管理权限；入口负责参数范围校验。 */
    void updateStatus(UserContextBo actor, Integer id, Integer status);

    /** 公开注册入口使用：校验邀请码有效、角色存在后用 used_count CAS 占用一次使用次数，失败统一拒绝且不暴露原因。 */
    InviteCodeBo consumeByCode(String code);
}
