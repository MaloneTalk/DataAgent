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
package io.github.malonetalk.service.datasource;

import io.github.malonetalk.model.bo.DatasourceTestBo;
import io.github.malonetalk.model.bo.PhysicalTableBo;
import io.github.malonetalk.model.dto.DatasourceDto;
import java.util.List;

/** 数据源连接与结构检查业务契约；实现与事务边界位于 impl 包。 */
public interface DatasourceInspectionService {

    /** 检查已保存的数据源连接，并持久化检查状态。 */
    DatasourceTestBo testConnection(Integer id);

    /** 测试尚未保存的连接配置，不创建数据源记录。 */
    DatasourceTestBo testConfiguration(DatasourceDto request);

    /** 实时读取物理表和视图，不写入语义缓存。 */
    List<PhysicalTableBo> listPhysicalTables(Integer id);
}
