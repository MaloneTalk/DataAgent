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
package io.github.malonetalk.agent.tools.impls;

import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;
import io.github.malonetalk.agent.tools.DataAgentTool;
import io.github.malonetalk.agent.tools.RestTool;
import io.github.malonetalk.agent.tools.ToolDatasourceResolver;
import io.github.malonetalk.agent.tools.ToolExceptionMapper;
import io.github.malonetalk.agent.tools.ToolResultBoConverter;
import io.github.malonetalk.common.ToolCallConstants;
import io.github.malonetalk.config.properties.ResultSnapshotProperties;
import io.github.malonetalk.infrastructure.sql.SqlExecutor;
import io.github.malonetalk.infrastructure.sql.SqlExecutor.SqlExecution;
import io.github.malonetalk.model.bo.QuerySnapshotBo;
import io.github.malonetalk.model.bo.SqlToolMetadataBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.ToolResultBo;
import io.github.malonetalk.model.converter.ChartConverter;
import io.github.malonetalk.model.converter.ResultPreviewConverter;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.service.asset.ResultSnapshotService;
import io.github.malonetalk.service.metric.MetricClarificationService;
import java.util.Map;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;

/** 执行授权 SELECT 并保存有界完整结果，向模型仅展示前 100 行预览。 */
@Component
@AllArgsConstructor
public class PreviewDataTool implements DataAgentTool {

    private final MetricClarificationService clarification;

    private final ToolDatasourceResolver datasourceResolver;
    private final SqlExecutor sqlExecutor;
    private final ToolExceptionMapper toolExceptionMapper;
    private final ChartConverter chartConverter;
    private final ResultSnapshotService snapshots;
    private final ResultSnapshotProperties properties;
    private final ResultPreviewConverter preview;

    /** 在当前会话权限内执行查询，以 Result ID 保存结果并返回有限预览和统计。 */
    @RestTool
    @Tool(
            name = ToolCallConstants.PREVIEW_DATA,
            converter = ToolResultBoConverter.class,
            description =
                    """
                    预览真实数据：执行经过表列授权和 JOIN 校验的单条只读 SELECT，仅向模型展示前 100 行及基础统计。
                    服务端保存配置上限内的完整结果，返回 Result ID；前 100 行只是展示预览，不是快照的保存上限。
                    会话历史只保存有限预览、统计和结果引用，完整数据及元信息都保存在快照文件中。
                    适用于查看真实样本、验证筛选条件，或查询后续分析与导出所需的数据。
                    查询前使用 get_tables/get_table_schema 确认表列；涉及指标时先用 get_metric_caliber 确认口径。
                    返回 Result ID、已保存行数、列统计和预览文本；列统计覆盖全部已保存行，不自动代表整张表。
                    truncated=true 表示原 SQL 还有结果未保存，总查询行数未知，不能把该快照交给 Python、图表、报告或导出。
                    总体统计可先在 SQL 中聚合，也可用 execute_python 读取未截断 Result ID 的完整数据计算，不能仅汇总展示的前 100 行。
                    SQL 中显式 LIMIT 只定义本次查询范围，truncated=false 也不代表已读取整张表。
                    内置聊天后续计算使用 execute_python(result_id)，直接导出已有结果使用 export_table(result_id, title)，都不必重新查询。
                    生成图表使用 generate_chart；保存报告使用 generate_report。请求追踪 traceId 不能替代 Result ID。
                    execute_python、export_table、generate_chart、generate_report 仅供内置聊天使用；外部 REST/CLI 按实际工具目录调用。
                    不支持 INSERT、UPDATE、DELETE 等写操作。预览文本还受字符上限限制。
                    """)
    public ToolResultBo previewData(
            @ToolParam(
                            name = "datasource_id",
                            description = "数据源 ID。仅在当前会话恰好有一个可选数据源时可省略；多个时必须指定。",
                            required = false)
                    Integer datasourceId,
            @ToolParam(
                            name = "sql",
                            description =
                                    "用于查询的单条只读 SELECT；仅展示前 100 行，配置上限内的完整结果保存在返回的 Result ID 中。")
                    String sql,
            ToolCallContext ctx) {
        return toolExceptionMapper.runResult(
                () -> {
                    clarification.requireResolved(ctx);
                    DatasourcePo datasource = datasourceResolver.resolve(ctx, datasourceId);
                    SqlExecution execution =
                            sqlExecutor.executeDetailed(
                                    datasource,
                                    sql,
                                    ctx,
                                    properties.getMaxRows(),
                                    properties.getMaxBytes());
                    var metadata =
                            SqlToolMetadataBo.builder()
                                    .datasourceId(datasource.getId())
                                    .datasourceName(datasource.getName())
                                    .databaseName(datasource.getDatabaseName())
                                    .executedSql(execution.executedSql())
                                    .authorizedColumns(execution.authorizedColumns())
                                    .returnedRows(execution.result().rows().size())
                                    .truncated(execution.result().truncated())
                                    .build();
                    Map<String, Object> resultMetadata = chartConverter.toMetadata(metadata);
                    resultMetadata.remove("authorizedColumns");
                    var snapshot =
                            chartConverter.querySnapshot(sql, execution.result()).toBuilder()
                                    .source(metadata)
                                    .build();
                    resultMetadata.put(QuerySnapshotBo.METADATA_KEY, snapshots.save(snapshot, ctx));
                    return new ToolResultBo(
                            "Result ID: "
                                    + snapshot.resultId()
                                    + "\n以下仅展示前 100 行；Result ID 引用全部已保存行，展示省略不表示快照截断。\n"
                                    + preview.format(snapshot.result()),
                            resultMetadata);
                });
    }
}
