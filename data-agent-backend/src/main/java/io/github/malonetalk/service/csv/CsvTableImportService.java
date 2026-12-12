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

import io.github.malonetalk.model.po.CsvImportPo;
import io.github.malonetalk.model.po.DatasourcePo;
import java.util.function.LongConsumer;
import java.util.function.Predicate;

/** CSV 导入库的物理表写入与清理能力。 */
public interface CsvTableImportService {

    /** 验证原文件并为当前批次建表、分批写入，返回数据行数；已提交批次由失败补偿整表清理。 */
    long importTable(CsvImportPo task, DatasourcePo datasource, LongConsumer progress)
            throws Exception;

    /** 验证任务的数据源归属后幂等删除其系统生成的物理表。 */
    void drop(CsvImportPo task, DatasourcePo datasource) throws Exception;

    /** 发现系统命名空间内的候选表，在删除前逐一重查注册状态，避免误删并发新建表。 */
    void dropOrphanTables(DatasourcePo datasource, Predicate<String> registered) throws Exception;
}
