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

import io.github.malonetalk.infrastructure.datasource.DataSourceType;
import io.github.malonetalk.model.bo.JdbcDriverBo;
import io.github.malonetalk.model.po.JdbcDriverPo;
import java.util.List;
import java.util.Optional;

/** JDBC 驱动只读查询契约。 */
public interface JdbcDriverQueryService {

    /** 按创建时间倒序返回全部未删除的 JDBC 驱动及依赖列表。 */
    List<JdbcDriverBo> findAll();

    /** 读取指定驱动及依赖列表，不存在时抛出资源不存在错误。 */
    JdbcDriverBo requireById(Integer id);

    /** 查询指定 ID 的可用驱动；不存在或状态不是 READY 时返回 empty。 */
    Optional<JdbcDriverPo> findReadyById(Integer id);

    /** 按精确 Maven 坐标查询已就绪的驱动，用于重复安装时复用。 */
    Optional<JdbcDriverPo> findReadyByCoordinates(
            String groupId, String artifactId, String version);

    /** 按精确 Maven 坐标查询最近一条未删除的驱动记录（含安装中、待确认、失败），用于幂等提交。 */
    Optional<JdbcDriverPo> findLatestByCoordinates(
            String groupId, String artifactId, String version);

    /** 根据数据源选择的驱动解析连接模板：内置 MySQL 及已知驱动映射到对应模板，其余返回自定义模板；驱动不存在或未就绪时报错。 */
    DataSourceType resolveTemplate(Integer driverId);
}
