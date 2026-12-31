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
package io.github.malonetalk.service.semantic;

import io.github.malonetalk.model.po.TableInfo;
import java.util.List;
import java.util.Map;

/** 语义对象元数据业务契约；实现与事务边界位于 impl 包。 */
public interface SemanticObjectQueryService {

    /** 确认数据源存在后读取已同步的表和视图，供权限配置页展示全部可配置对象。 */
    List<TableInfo> objects(Integer datasourceId);

    /** 确认数据源存在后返回已同步表和视图的名称，供授权对象选择器使用。 */
    List<String> tableNames(Integer datasourceId);

    /** 确认数据源存在后按表名聚合已同步的列名，返回“表名到列名列表”的映射供列权限配置使用。 */
    Map<String, List<String>> columns(Integer datasourceId);
}
