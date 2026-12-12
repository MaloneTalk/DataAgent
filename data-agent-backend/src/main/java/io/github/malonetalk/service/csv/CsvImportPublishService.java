/*
 * Copyright (C) 2026 github.com/MaloneTalk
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

    /** 读取导入库的实际表结构并生成语义同步输入；外部读取不占用元数据库发布事务。 */
    TableSyncSourceBo snapshot(CsvImportPo task, DatasourcePo datasource);

    /** 校验当前同步批次，在同一事务中发布语义元数据并将任务标记为 READY。 */
    void publish(CsvImportPo task, TableSyncSourceBo snapshot);
}
