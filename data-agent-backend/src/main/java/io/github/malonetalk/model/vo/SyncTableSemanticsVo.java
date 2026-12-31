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
package io.github.malonetalk.model.vo;

import io.github.malonetalk.model.bo.SyncTableResult;
import java.util.List;

/** 语义同步完成后的 HTTP 统计响应。 */
public record SyncTableSemanticsVo(
        int addedTables,
        int reactivatedTables,
        int updatedTables,
        int missingTablesMarked,
        int addedColumns,
        int reactivatedColumns,
        int updatedColumns,
        int missingColumnsMarked,
        List<SyncTableResult> results)
        implements BaseVo {}
