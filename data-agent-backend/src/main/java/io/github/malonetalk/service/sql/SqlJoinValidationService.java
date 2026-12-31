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

import net.sf.jsqlparser.statement.select.Select;

/** SQL 连接关系校验，不负责替代用户的数据权限判定。 */
public interface SqlJoinValidationService {
    /**
     * 对已授权用户的原始 SELECT 校验连接方向、完整关系键与目标主键。
     * 不支持的连接或不能证明保持行粒度的查询抛出 SQL_NOT_ALLOWED。
     */
    void validate(Integer datasourceId, Select select);
}
