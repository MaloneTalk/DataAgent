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

import io.github.malonetalk.entity.TableInfo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.po.DatasourcePo;
import java.util.List;
import java.util.Map;

/** 数据源管理元数据业务契约；实现与事务边界位于 impl 包。 */
public interface DatasourceMetadataQueryService {

    /** 读取数据源中已同步的表和视图，供管理页面展示。 */
    List<TableInfo> objects(Integer datasourceId);

    /** 读取数据源中已同步的表名称。 */
    List<String> tableNames(Integer datasourceId);

    /** 读取已同步的列元数据；按数据源及传入的表范围限定查询。 */
    Map<String, List<String>> columns(Integer datasourceId);

    /** 列出当前用户可访问的启用数据源，供调用方选择。 */
    List<DatasourcePo> options(UserContextBo user);
}
