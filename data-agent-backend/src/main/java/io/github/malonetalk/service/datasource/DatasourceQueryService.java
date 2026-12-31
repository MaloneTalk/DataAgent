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

import io.github.malonetalk.model.bo.DatasourceViewBo;
import io.github.malonetalk.model.po.DatasourcePo;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** 数据源查询业务契约；实现与事务边界位于 impl 包。 */
public interface DatasourceQueryService {

    /** 按 ID 读取数据源完整连接配置；不存在时抛出资源不存在错误，调用方负责访问授权及所需启停状态检查。 */
    DatasourcePo requireById(Integer id);

    /** 按创建时间倒序返回全部数据源配置，包含启用和停用记录；不按当前用户授权过滤。 */
    List<DatasourcePo> findAll();

    /** 返回全部数据源及其绑定 JDBC 驱动的展示信息，包含配置的内置驱动与驱动失效状态。 */
    List<DatasourceViewBo> findAllViews();

    /** 按 ID 查找数据源连接配置，ID 为空或记录不存在时返回 empty；不检查当前用户权限和数据源启用状态。 */
    Optional<DatasourcePo> findById(Integer id);

    /** 按持久化状态编码筛选数据源并按创建时间倒序返回；用于获取启用或停用数据源，不执行用户权限过滤。 */
    List<DatasourcePo> findByStatus(String status);

    /** 返回候选 ID 集合中已启用的数据源配置，忽略不存在或停用的记录；空集合直接返回空结果，不能扩大为全量查询。 */
    List<DatasourcePo> findActiveByIds(Collection<Integer> ids);

    /** 按数据源类型编码筛选配置并按创建时间倒序返回，保留原启停状态；调用方负责授权范围过滤。 */
    List<DatasourcePo> findByType(String type);
}
