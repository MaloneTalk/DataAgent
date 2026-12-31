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
package io.github.malonetalk.service.metric;

import io.github.malonetalk.spi.TableDeletionParticipant;

/** 表删除流程中的指标引用约束。 */
public interface MetricTableDeletionService extends TableDeletionParticipant {

    /** 检查表是否仍被任意指标定义引用；供 CSV 删除事务在实际清理之前否决删除。 */
    void requireUnreferenced(Integer datasourceId, String tableName);
}
