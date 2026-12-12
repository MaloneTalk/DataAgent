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

import io.github.malonetalk.model.bo.UserPatBo;
import io.github.malonetalk.model.bo.UserPatCreateResultBo;
import io.github.malonetalk.model.dto.UserPatCreateDto;
import java.util.List;
import java.util.Optional;

/** 个人访问令牌业务契约；实现与事务边界位于 impl 包。 */
public interface UserPatService {

    /** 创建本人访问令牌；只在创建结果中返回一次明文。 */
    UserPatCreateResultBo create(Integer userId, UserPatCreateDto request);

    /** 列出指定用户的个人访问令牌，不返回令牌明文。 */
    List<UserPatBo> list(Integer userId);

    /** 吊销本人持有的指定令牌。 */
    void revoke(Integer userId, Long id);

    /** 验证令牌有效性并更新使用信息；无效凭据返回 empty。 */
    Optional<UserPatBo> authenticate(String rawToken);
}
