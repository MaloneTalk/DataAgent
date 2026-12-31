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
package io.github.malonetalk.service.semantic;

import io.github.malonetalk.model.bo.DataPermissionScopeBo;
import io.github.malonetalk.model.po.LogicalTableRelation;

/** 逻辑关系写入前的完整性校验，调用方拥有写事务和数据源锁。 */
public interface RelationValidationService {
    /**
     * 检查当前授权、表列存在性、关系基数和重复定义，并填充解析后的表 ID。
     * 校验失败抛出业务异常，不执行关系持久化。
     */
    void validate(LogicalTableRelation relation, DataPermissionScopeBo scope);
}
