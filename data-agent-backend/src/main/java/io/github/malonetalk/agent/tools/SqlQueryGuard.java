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
package io.github.malonetalk.agent.tools;

import io.github.malonetalk.model.bo.PreparedSqlQueryBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.service.metric.MetricClarificationService;
import io.github.malonetalk.service.sql.SqlExecutionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 外部 SQL 类工具共用的前置校验：指标澄清、数据源范围、只读 SQL/表列/JOIN 权限。 */
@Component
@RequiredArgsConstructor
public class SqlQueryGuard {
    private final MetricClarificationService clarification;
    private final ToolDatasourceResolver datasourceResolver;
    private final SqlExecutionService sqlExecution;

    /**
     * 按当前工具上下文校验指标澄清和数据源后，对 SQL 做只读、表列权限与 JOIN 授权。
     * 后续预览、快照或流式导出都必须使用返回的已授权查询执行。
     */
    public PreparedSqlQueryBo prepare(ToolCallContext context, Integer datasourceId, String sql) {
        clarification.requireResolved(context);
        DatasourcePo datasource = datasourceResolver.resolve(context, datasourceId);
        var authorized = sqlExecution.authorizeSelect(datasource, sql, context.userId());
        return new PreparedSqlQueryBo(datasource, sql, authorized);
    }
}
