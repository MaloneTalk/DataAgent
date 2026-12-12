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
package io.github.malonetalk.service.sql;

import io.github.malonetalk.model.bo.AuthorizedSqlBo;
import io.github.malonetalk.model.po.DatasourcePo;
import java.util.Map;
import java.util.Set;
import net.sf.jsqlparser.statement.select.Select;

/** SQL 授权入口；权限加载与语句改写通过实现类协调。 */
public interface SqlPermissionService {
    /**
     * 校验 userId 的 SQL 执行权限及 datasource 上的表列范围，拒绝不可访问的数据引用。
     * 对受限用户原地改写 select 为授权列投影，返回该 AST 与规范化的可见列清单；不执行查询或校验 JOIN 粒度。
     */
    AuthorizedSqlBo authorize(Integer userId, DatasourcePo datasource, Select select);

    /**
     * 复用已有结果时，按当前权限重新检查原 SQL，并结合 previousColumns 中保存的历史列范围识别撤权。
     * 对受限用户原地改写传入 select，返回当前授权 AST 和可见列清单；权限不足时拒绝复用结果。
     */
    AuthorizedSqlBo authorize(
            Integer userId,
            DatasourcePo datasource,
            Select select,
            Map<String, Set<String>> previousColumns);
}
