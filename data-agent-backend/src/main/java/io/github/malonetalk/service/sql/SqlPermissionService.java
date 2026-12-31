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
package io.github.malonetalk.service.sql;

import io.github.malonetalk.model.bo.AuthorizedSqlBo;
import io.github.malonetalk.model.po.DatasourcePo;
import java.util.Map;
import java.util.Set;
import net.sf.jsqlparser.statement.select.Select;

/** SQL 授权入口；权限加载与语句改写通过实现类协调。 */
public interface SqlPermissionService {
    /**
     * 校验当前用户的 SQL 执行权限、表列和行范围，原地改写查询并返回授权 AST、绑定参数和权限摘要。
     * @param userId 当前执行用户
     * @param datasource 查询所属数据源
     * @param select 待授权的只读语句
     * @param previousColumns 首次执行传空映射，复用快照时传历史列范围以识别撤权
     */
    AuthorizedSqlBo authorize(
            Integer userId,
            DatasourcePo datasource,
            Select select,
            Map<String, Set<String>> previousColumns);
}
