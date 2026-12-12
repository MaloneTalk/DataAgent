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

@Component
@AllArgsConstructor
public class ExecuteSqlTool implements DataAgentTool {

    private final MetricClarificationService clarification;

    private final ToolDatasourceResolver datasourceResolver;
    private final SqlExecutor sqlExecutor;
    private final ToolExceptionMapper toolExceptionMapper;
    private final ChartConverter chartConverter;
    private final ResultSnapshotService snapshots;
    private final ResultSnapshotProperties properties;
    private final ResultPreviewConverter preview;

    @RestTool
    @Tool(
            name = "execute_sql",
            converter = ToolResultBoConverter.class,
            description =
                    "Execute an authorized SELECT once and store its complete bounded result."
                        + " Returns a Result ID, at most 50 preview rows, stored row count and"
                        + " column statistics. Use execute_python with that Result ID to process"
                        + " all stored rows and optionally export CSV/XLSX/JSON. If snapshot"
                        + " truncated is true, filter or aggregate the SQL before analysis."
                        + " INSERT/UPDATE/DELETE and other modification operations are not"
                        + " supported.")
    public ToolResultBo executeSql(
            @ToolParam(
                            name = "datasource_id",
                            description =
                                    "Datasource id. Optional only when exactly one datasource is"
                                            + " available.",
                            required = false)
                    Integer datasourceId,
            @ToolParam(name = "sql", description = "The SELECT SQL query statement to execute")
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
                                    + "\n"
                                    + preview.format(snapshot.result()),
                            resultMetadata);
                });
    }
}
