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
    /** 校验用户执行权限并改写 SELECT 为授权列投影；拒绝不可见表列，返回执行时的列快照。 */
    AuthorizedSqlBo authorize(Integer userId, DatasourcePo datasource, Select select);

    /** 复用历史结果时重新授权，并用之前的列快照识别已撤销的列；原地改写传入 AST。 */
    AuthorizedSqlBo authorize(
            Integer userId,
            DatasourcePo datasource,
            Select select,
            Map<String, Set<String>> previousColumns);
}
