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

import io.github.malonetalk.model.bo.SemanticSyncDiffBo;
import io.github.malonetalk.model.bo.TableSyncSourceBo;
import io.github.malonetalk.model.po.ColumnInfo;
import io.github.malonetalk.model.po.TableInfo;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 语义同步差异计算业务契约；实现与事务边界位于 impl 包。 */
public interface SemanticSyncDiffService {

    /** 比较物理结构与已有元数据，生成待应用的同步差异，不写库。 */
    SemanticSyncDiffBo compareTables(
            List<TableSyncSourceBo> presentTables,
            List<String> missingTables,
            Map<String, TableInfo> existingTableIndex,
            Map<String, List<ColumnInfo>> columnsByTableName);

    /** 比较已有对象的物理状态，生成刷新结果，不写库。 */
    SemanticSyncDiffBo comparePhysicalStatus(
            List<TableInfo> semanticTables,
            Map<String, List<ColumnInfo>> columnsByTableName,
            Set<String> physicalTableNames,
            Map<String, Set<String>> physicalColumnNamesByTable);
}
