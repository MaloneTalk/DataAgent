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

import io.github.malonetalk.model.po.CsvImportPo;
import io.github.malonetalk.model.po.DatasourcePo;
import java.util.function.LongConsumer;
import java.util.function.Predicate;

/** CSV 导入库的物理表写入与清理能力。 */
public interface CsvTableImportService {

    /** 校验原 CSV 哈希与任务数据源归属，为当前批次建表并分批写入，向 progress 回报累计行数并返回总行数；失败后的整表补偿由调用方负责。 */
    long importTable(CsvImportPo task, DatasourcePo datasource, LongConsumer progress)
            throws Exception;

    /** 验证任务的数据源归属后幂等删除其系统生成的物理表。 */
    void drop(CsvImportPo task, DatasourcePo datasource) throws Exception;

    /** 扫描指定托管数据源中系统命名的候选表，在删除前用 registered 逐一重查任务登记状态，仅删除未登记表以保护并发导入。 */
    void dropOrphanTables(DatasourcePo datasource, Predicate<String> registered) throws Exception;
}
