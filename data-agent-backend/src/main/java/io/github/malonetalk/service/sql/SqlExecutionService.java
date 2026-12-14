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

import io.github.malonetalk.infrastructure.sql.SqlRowChunkConsumer;
import io.github.malonetalk.model.bo.AuthorizedSqlBo;
import io.github.malonetalk.model.bo.SqlExecutionBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.po.DatasourcePo;
import java.util.Map;
import java.util.Set;

/** Authorizes source queries and coordinates bounded JDBC execution. */
public interface SqlExecutionService {
    /**
     * 先检查用户的 SQL 执行权限、表列访问权限和原始查询的 JOIN 规则，再执行授权后的只读 SQL。
     * maxRows 限制保存行数，额外探测一行判断截断；maxBytes 限制结果大小，context 承载用户及取消信号。
     * 返回实际执行的 SQL、有界查询结果及授权列快照，供后续保存和权限重验。
     */
    SqlExecutionBo executeDetailed(
            DatasourcePo datasource,
            String sql,
            ToolCallContext context,
            int maxRows,
            long maxBytes);

    /** 使用已授权查询执行有界 JDBC 查询，按 maxRows 探测截断并按 maxBytes 限制结果大小。 */
    SqlExecutionBo executeAuthorized(
            DatasourcePo datasource,
            AuthorizedSqlBo authorized,
            ToolCallContext context,
            int maxRows,
            long maxBytes);

    /**
     * 使用已授权查询流式执行只读 SQL，不保存完整结果列表；每批最多回调 chunkRows 行。
     * 超过 maxRows、查询超时、取消或写出失败时中止执行并关闭 JDBC 查询。
     */
    void streamAuthorized(
            DatasourcePo datasource,
            AuthorizedSqlBo authorized,
            ToolCallContext context,
            int maxRows,
            int chunkRows,
            int timeoutSeconds,
            SqlRowChunkConsumer consumer);

    /**
     * 解析单条只读 SELECT，校验用户执行和表列权限，并在授权通过后校验原 SQL 的 JOIN 关系。
     * 返回改写后的授权查询 AST 与本次可见列清单；不连接数据库执行查询。
     */
    AuthorizedSqlBo authorizeSelect(DatasourcePo datasource, String sql, Integer userId);

    /**
     * 为复用已有结果重新校验原 SQL 的当前表列权限和 JOIN 规则。
     * previousColumns 是保存结果时的授权列清单，用于识别权限变化后原结果中已不可访问的列；
     * 成功返回当前授权查询与列清单，不重新执行 SQL。
     */
    AuthorizedSqlBo authorizeSelect(
            DatasourcePo datasource,
            String sql,
            Integer userId,
            Map<String, Set<String>> previousColumns);
}
