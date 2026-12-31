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
package io.github.malonetalk.service.datasource;

import io.github.malonetalk.model.bo.DatasourceTestBo;
import io.github.malonetalk.model.bo.PhysicalTableBo;
import io.github.malonetalk.model.dto.DatasourceDto;
import java.util.List;

/** 数据源连接与结构检查业务契约；实现与事务边界位于 impl 包。 */
public interface DatasourceInspectionService {

    /** 使用已保存的连接配置探测数据库，返回成功标志与说明并持久化测试状态；不改变数据源启停状态。 */
    DatasourceTestBo testConnection(Integer id);

    /** 使用传入连接配置探测数据库并返回成功标志与说明；用于编辑表单测试，不保存配置或测试状态。 */
    DatasourceTestBo testConfiguration(DatasourceDto request);

    /** 实时读取数据源物理表和视图，过滤尚未发布的 CSV 表后按名称排序返回；不执行语义同步，入口负责数据源管理权限。 */
    List<PhysicalTableBo> listPhysicalTables(Integer id);
}
