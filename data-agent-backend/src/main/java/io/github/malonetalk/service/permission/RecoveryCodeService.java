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

import io.github.malonetalk.model.bo.RecoveryCodesBo;

/** 一次性恢复码业务契约；明文只在生成时返回一次，数据库只保存摘要。 */
public interface RecoveryCodeService {

    /** 为用户生成一组新的恢复码并返回明文；已有恢复码会被逻辑删除。 */
    RecoveryCodesBo regenerate(Integer userId);

    /** 校验并消费一枚恢复码；不匹配或已使用时抛出业务错误。 */
    void verifyAndConsume(Integer userId, String code);

    /** 删除指定用户全部恢复码；用于删除最后一个验证因子后的状态清理。 */
    void clear(Integer userId);
}
