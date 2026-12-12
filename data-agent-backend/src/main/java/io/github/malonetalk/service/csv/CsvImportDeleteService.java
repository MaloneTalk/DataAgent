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

/** CSV 删除的两阶段元数据事务，外部文件和物理表清理由调用方协调。 */
public interface CsvImportDeleteService {

    /** 在数据源锁内检查跨域引用并登记 DELETING；返回删除前快照，供事务外清理物理表和文件。 */
    CsvImportPo begin(String id);

    /** 重新校验删除预留状态，在同一事务中清理权限、语义元数据和导入记录。 */
    void finish(CsvImportPo task);
}
