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

/** CSV 任务恢复与外部资源补偿清理。 */
public interface CsvImportCleanupService {

    /** 尽力清理已失去状态所有权的旧批次表；清理失败记录日志，不覆盖新批次状态。 */
    void discardStaleTable(CsvImportPo task);

    /** 删除失败导入的物理表，并按当前批次条件推进清理成功或失败状态。 */
    void cleanupTable(CsvImportPo task);

    /** 尽力删除暂存文件，成功后清空当前批次的文件保留期限。 */
    void removeFile(CsvImportPo task);

    /** 执行周期恢复：处理超时和过期任务，清理没有记录对应的暂存文件与托管表。 */
    void cleanup();
}
