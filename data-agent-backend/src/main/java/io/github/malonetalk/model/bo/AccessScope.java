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
package io.github.malonetalk.model.bo;

import java.util.Optional;

/**
 * 会话及资产的可见范围。调用方先完成权限判定，再显式选择全量或本人范围；
 * 缺失用户身份不能隐式获得全量访问权限。
 */
public sealed interface AccessScope permits AccessScope.All, AccessScope.OwnedBy {

    /** 全量范围返回 empty；仅在持久层参数绑定时才转换为可空的用户过滤条件。 */
    Optional<Integer> userId();

    /** 仅供已确认具有全量访问权限的调用路径使用，本方法本身不执行鉴权。 */
    static AccessScope all() {
        return All.INSTANCE;
    }

    static AccessScope ownedBy(int userId) {
        return new OwnedBy(userId);
    }

    enum All implements AccessScope {
        INSTANCE;

        @Override
        public Optional<Integer> userId() {
            return Optional.empty();
        }
    }

    /** 按数据库记录的所有者过滤，不通过解析会话 ID 推断归属。 */
    record OwnedBy(int ownerId) implements AccessScope {
        public OwnedBy {
            if (ownerId <= 0) {
                throw new IllegalArgumentException("User identity must be positive");
            }
        }

        @Override
        public Optional<Integer> userId() {
            return Optional.of(ownerId);
        }
    }
}
