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

import io.github.malonetalk.enums.CsvImportStatus;
import io.github.malonetalk.model.po.CsvImportPo;

/** 工作线程和补偿流程共用的导入任务原子状态操作。 */
public interface CsvTaskStateService {

    /** 按任务 ID、attempt 和预期状态比较并交换；仅成功时同步更新调用方任务快照。 */
    boolean transition(CsvImportPo task, CsvImportStatus from, CsvImportStatus to);

    /** 只为仍处于 IMPORTING 的当前批次记录进度，失去所有权时中断工作线程。 */
    void recordProgress(CsvImportPo task, long rows);

    /** 将行数与 DATA_READY 一次写入；返回是否仍拥有当前导入批次。 */
    boolean completeImport(CsvImportPo task, long rows);

    /** 将错误摘要和目标失败状态一次写入；返回成功与否供调用方决定是否执行补偿。 */
    boolean recordFailure(CsvImportPo task, CsvImportStatus target, String message);
}
