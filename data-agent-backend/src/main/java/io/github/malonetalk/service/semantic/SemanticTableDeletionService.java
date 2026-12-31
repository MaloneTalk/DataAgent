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

import io.github.malonetalk.spi.TableDeletionParticipant;

/** 表语义删除协作业务契约；实现与事务边界位于 impl 包。 */
public interface SemanticTableDeletionService extends TableDeletionParticipant {

    /** 在删除前检查本领域引用；存在引用时拒绝，不执行清理写入。 */
    void requireUnreferenced(Integer datasourceId, String tableName);

    /** 清理本领域持有的表元数据；由删除协调者提供事务和锁边界。 */
    void removeMetadata(Integer datasourceId, String tableName);
}
