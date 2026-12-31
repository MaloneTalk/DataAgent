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
package io.github.malonetalk.service.csv;

import io.github.malonetalk.model.bo.TableSyncSourceBo;
import io.github.malonetalk.model.po.CsvImportPo;
import io.github.malonetalk.model.po.DatasourcePo;

/** 导入数据到语义层的发布能力。 */
public interface CsvImportPublishService {

    /** 先验证 task 是当前有效的 SYNCING 批次，再读取所属导入库实际表结构并生成同步输入；表无字段时拒绝，外部读取不占用发布事务。 */
    TableSyncSourceBo snapshot(CsvImportPo task, DatasourcePo datasource);

    /** 锁定数据源并核对当前 SYNCING 批次及物理表名称，将 snapshot 语义元数据与 READY 状态在同一事务中发布；过期批次拒绝写入。 */
    void publish(CsvImportPo task, TableSyncSourceBo snapshot);
}
