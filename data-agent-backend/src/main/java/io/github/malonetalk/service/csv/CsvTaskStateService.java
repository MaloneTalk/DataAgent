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

import io.github.malonetalk.enums.CsvImportStatus;
import io.github.malonetalk.model.po.CsvImportPo;
import java.util.List;

/** 工作线程和补偿流程共用的导入任务原子状态操作。 */
public interface CsvTaskStateService {

    /**
     * 按创建时间读取待导入或待同步的任务，供后台线程池轮询。
     *
     * @param datasourceId CSV 托管数据源 ID
     * @param limit 单次读取上限，由线程池容量决定
     * @return 最多 limit 条待执行任务
     */
    List<CsvImportPo> findDispatchCandidates(int datasourceId, int limit);

    /** 仅当数据库任务 ID、attemptId 和 from 状态均匹配时切换到 to；成功返回 true 并更新 task 快照，失去批次所有权时返回 false。 */
    boolean transition(CsvImportPo task, CsvImportStatus from, CsvImportStatus to);

    /** 仅为 task 对应且仍处于 IMPORTING 的批次记录累计 rows；批次或状态变化时抛出异常，中止旧工作线程继续导入。 */
    void recordProgress(CsvImportPo task, long rows);

    /** 仅将当前 IMPORTING 批次的总行数和 DATA_READY 状态一次写入；成功更新 task 快照并返回 true，批次失效返回 false。 */
    boolean completeImport(CsvImportPo task, long rows);

    /** 仅在 task 批次和当前状态仍匹配时写入 target 失败状态及截断的错误摘要；返回是否成功取得失败处理权，供调用方决定补偿。 */
    boolean recordFailure(CsvImportPo task, CsvImportStatus target, String message);
}
