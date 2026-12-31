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

import io.github.malonetalk.model.bo.UserPatBo;
import io.github.malonetalk.model.bo.UserPatCreateResultBo;
import io.github.malonetalk.model.dto.UserPatCreateDto;
import java.util.List;
import java.util.Optional;

/** 个人访问令牌业务契约；实现与事务边界位于 impl 包。 */
public interface UserPatService {

    /** 为入口已确认的本人 userId 创建访问令牌，校验名称、有效期及活跃令牌数量上限；仅创建结果返回一次明文。 */
    UserPatCreateResultBo create(Integer userId, UserPatCreateDto request);

    /** 按创建时间倒序列出本人令牌的前缀、有效期、吊销和使用时间；入口须绑定本人 userId，不返回明文或哈希。 */
    List<UserPatBo> list(Integer userId);

    /** 校验令牌属于 userId 后登记吊销时间；重复吊销幂等，令牌不存在或属于他人时统一返回资源不存在。 */
    void revoke(Integer userId, Long id);

    /** 校验令牌格式、哈希、有效期和吊销状态，成功时返回令牌业务信息并节流更新使用时间；无效令牌返回 empty，账号状态由认证入口另查。 */
    Optional<UserPatBo> authenticate(String rawToken);
}
