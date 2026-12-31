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

import io.github.malonetalk.model.bo.DataPermissionScopeBo;
import io.github.malonetalk.model.po.CsvImportPo;
import io.github.malonetalk.model.po.DatasourcePo;
import java.util.Set;
import java.util.function.Predicate;

/** 数据源表的发布可用性边界；只收窄既有权限，不授予原本禁止访问的表。 */
public interface TableAvailabilityService {
    /** 判断数据源是否由导入任务管理，从而需要按发布状态限制可见表。 */
    boolean managed(DatasourcePo datasource);

    /** 返回当前已发布、可供查询的表名集合，不包含发布中的导入表。 */
    Set<String> readyTableNames(DatasourcePo datasource);

    /** 将现有数据权限收窄到已发布表，保留调用方原有的表列授权边界。 */
    DataPermissionScopeBo restrict(DatasourcePo datasource, DataPermissionScopeBo scope);

    /** 为一次读取获取可用表过滤条件；导入状态变化后必须重新获取，不跨操作缓存。 */
    Predicate<String> readyFilter(DatasourcePo datasource);

    /** 要求指定表已发布可读；不可用时中止当前业务操作。 */
    void requireReady(DatasourcePo datasource, String table);

    /** 允许发布流程检查当前任务处于 SYNCING 阶段的导入表，尚未 READY 时也可检查。 */
    void requireImportTable(DatasourcePo datasource, CsvImportPo task);
}
