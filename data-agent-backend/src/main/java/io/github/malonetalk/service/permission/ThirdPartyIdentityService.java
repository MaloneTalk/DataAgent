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

import io.github.malonetalk.model.bo.UserIdentityBo;
import io.github.malonetalk.spi.identity.ThirdPartyIdentityBo;
import java.util.List;
import java.util.Optional;

/** 本地账号与第三方身份绑定关系业务契约；绑定记录保留逻辑删除历史。 */
public interface ThirdPartyIdentityService {

    /** 按平台与第三方稳定标识查找未删除的绑定本地账号 ID。 */
    Optional<Integer> findBoundUserId(String provider, String externalUserId);

    /** 返回指定本地账号的全部有效第三方绑定，包含当前平台显示名快照。 */
    List<UserIdentityBo> listByUser(Integer userId);

    /** 判断指定账号是否至少绑定了一个当前启用平台的第三方身份，用于兜底登录方式校验。 */
    boolean hasEnabledBinding(Integer userId);

    /** 在事务内锁定平台配置行后绑定第三方身份；同一身份可幂等绑定当前账号，绑定冲突时拒绝。 */
    void bind(Integer userId, String provider, ThirdPartyIdentityBo identity);

    /** 解除指定本地账号在某平台的有效绑定并保留逻辑删除记录；本地登录禁用且无其他启用绑定时拒绝，未存在绑定时按幂等成功处理。 */
    void unbind(Integer userId, String provider);
}
