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

/** CSV 删除的两阶段元数据事务，外部文件和物理表清理由调用方协调。 */
public interface CsvImportDeleteService {

    /** 在数据源锁内检查任务状态及跨域引用并登记 DELETING，返回删除前快照供事务外清理；用户删除权限和任务可见性由调用方先校验。 */
    CsvImportPo begin(String id);

    /** 要求物理表和文件已清理，重新验证 task 的删除预留状态后，在同一事务中清理表列授权、语义元数据和任务记录。 */
    void finish(CsvImportPo task);
}
