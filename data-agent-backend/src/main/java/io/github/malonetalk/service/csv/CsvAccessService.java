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

import io.github.malonetalk.model.bo.DataPermissionScopeBo;
import io.github.malonetalk.model.po.CsvImportPo;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.spi.TableAvailabilityPolicy;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/** CSV 表发布可见性，供权限和查询层通过接口读取就绪状态。 */
public interface CsvAccessService extends TableAvailabilityPolicy {

    /** 判断数据源是否由 CSV 导入管理；普通外部数据源不受 CSV 就绪状态限制。 */
    boolean managed(DatasourcePo datasource);

    /** 读取当前数据源已发布为 READY 的导入任务，供就绪表过滤使用。 */
    List<CsvImportPo> ready(DatasourcePo datasource);

    /** 返回已就绪物理表的规范化名称集合，不包含尚在导入或同步的表。 */
    Set<String> readyTableNames(DatasourcePo datasource);

    /** 将已有授权范围与已就绪 CSV 表取交集；仅收窄权限，不授予新表权限。 */
    DataPermissionScopeBo restrict(DatasourcePo datasource, DataPermissionScopeBo scope);

    /** 为本次读取生成就绪表过滤器；任务状态变化后必须重新获取。 */
    Predicate<String> readyFilter(DatasourcePo datasource);

    /** 检查表是否可供分析使用；非 CSV 数据源直接视为不受发布状态约束。 */
    boolean isReady(DatasourcePo datasource, String table);

    /** 要求 CSV 表已发布且属于指定数据源，否则拒绝读取。 */
    void requireReady(DatasourcePo datasource, String table);

    /** 验证同步任务的状态、批次及物理表归属，允许发布流程读取尚未公开的表。 */
    void requireImportTable(DatasourcePo datasource, CsvImportPo task);
}
