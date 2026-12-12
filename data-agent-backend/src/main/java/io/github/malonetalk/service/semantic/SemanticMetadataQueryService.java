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
package io.github.malonetalk.service.semantic;

import com.baomidou.mybatisplus.core.metadata.IPage;
import io.github.malonetalk.entity.ColumnInfo;
import io.github.malonetalk.entity.TableInfo;
import io.github.malonetalk.model.dto.TableSemanticPageQuery;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** 语义元数据查询业务契约；实现与事务边界位于 impl 包。 */
public interface SemanticMetadataQueryService {

    /** 按筛选条件读取表元数据分页，不执行行锁或额外授权。 */
    IPage<TableInfo> tablePage(
            IPage<TableInfo> page,
            TableSemanticPageQuery query,
            boolean descending,
            Integer roleId);

    /** 读取指定数据源的表元数据；传入名称集合为空时不扩大为全量查询。 */
    List<TableInfo> tables(Integer datasourceId);

    /** 按数据源和表名读取元数据；不存在返回 empty。 */
    Optional<TableInfo> table(Integer datasourceId, String name);

    /** 读取指定数据源的表元数据；传入名称集合为空时不扩大为全量查询。 */
    List<TableInfo> tables(Integer datasourceId, List<String> names);

    /** 读取已同步的列元数据；按数据源及传入的表范围限定查询。 */
    List<ColumnInfo> columns(Integer datasourceId);

    /** 读取已同步的列元数据；按数据源及传入的表范围限定查询。 */
    List<ColumnInfo> columns(Integer datasourceId, String table);

    /** 读取已同步的列元数据；按数据源及传入的表范围限定查询。 */
    List<ColumnInfo> columns(Integer datasourceId, List<String> tables);

    /** 批量读取指定表 ID 的列元数据；空集合返回空列表。 */
    List<ColumnInfo> columnsByTableIds(Integer datasourceId, Set<Integer> tableIds);

    /** 按数据源、表和列名读取列元数据；不存在返回 empty。 */
    Optional<ColumnInfo> column(Integer datasourceId, String table, String column);
}
