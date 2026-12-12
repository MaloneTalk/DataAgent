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

import io.github.malonetalk.model.po.DatasourcePo;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** 数据源查询业务契约；实现与事务边界位于 impl 包。 */
public interface DatasourceQueryService {

    /** 读取指定 ID 的记录；不存在时抛出资源不存在异常。 */
    DatasourcePo requireById(Integer id);

    /** 查询全部业务记录，保持业务定义的排序。 */
    List<DatasourcePo> findAll();

    /** 按 ID 查询记录，返回约定的业务数据。 */
    Optional<DatasourcePo> findById(Integer id);

    /** 按状态查询业务记录。 */
    List<DatasourcePo> findByStatus(String status);

    /** 批量读取指定 ID 中已启用的数据源；空集合直接返回空结果。 */
    List<DatasourcePo> findActiveByIds(Collection<Integer> ids);

    /** 按数据源类型查询记录。 */
    List<DatasourcePo> findByType(String type);
}
