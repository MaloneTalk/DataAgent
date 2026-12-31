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

import lombok.Builder;

@Builder
public record SyncTableResult(
        String tableName,
        boolean physicalTableFound,
        boolean tableAdded,
        boolean tableReactivated,
        boolean tableUpdated,
        // 本次同步是否对这张表执行了"标缺失"动作（语义层无记录则无动作，为 false）
        boolean tableMarkedAsMissing,
        int addedColumns,
        int reactivatedColumns,
        int updatedColumns,
        int missingColumnsMarked,
        String message) {}
