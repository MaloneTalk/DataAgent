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

import io.github.malonetalk.model.bo.SyncTableResult;
import io.github.malonetalk.model.bo.TableSyncSourceBo;
import io.github.malonetalk.model.po.ColumnInfo;
import io.github.malonetalk.model.po.TableInfo;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 语义同步写入业务契约；实现与事务边界位于 impl 包。 */
public interface SemanticSyncApplyService {

    /** 在持有数据源锁的事务中应用已计算的表列同步差异。 */
    List<SyncTableResult> applyTableSync(
            Integer datasourceId,
            List<TableSyncSourceBo> presentTables,
            List<String> missingTables);

    /** 刷新已同步对象的物理存在状态，不覆盖用户维护的语义。 */
    List<SyncTableResult> refreshPhysicalStatus(
            List<TableInfo> semanticTables,
            List<ColumnInfo> semanticColumns,
            Set<String> physicalTableNames,
            Map<String, Set<String>> physicalColumnNamesByTable);
}
