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
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.model.bo.ColumnPromptResponse;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.ToolResultBo;
import io.github.malonetalk.model.converter.TableSchemaConverter;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.service.permission.DataPermissionService;
import io.github.malonetalk.service.permission.PermissionService;
import io.github.malonetalk.service.semantic.ColumnSemanticService;
import io.github.malonetalk.service.semantic.JoinPathService;
import java.util.List;
import java.util.Map;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@AllArgsConstructor
public class GetTableSchemaTool implements DataAgentTool {

    private final PermissionService permissions;

    private final ToolDatasourceResolver datasourceResolver;
    private final DataPermissionService dataPermissions;
    private final ColumnSemanticService columnSemanticService;
    private final JoinPathService joinPaths;
    private final ToolExceptionMapper toolExceptionMapper;

    @RestTool
    @Tool(
            name = "get_table_schema",
            converter = ToolResultBoConverter.class,
            description =
                    """
                    Get synced semantic-layer schema information for the specified table, \
                    including column name, physical data type, semantic type, primary key flag, \
                    index hints and column descriptions. Call this tool before generating SQL. \
                    For multi-table SQL, use the metric's base table as table_name and supply target_tables \
                    to also find candidate JOIN plans, including intermediate tables, paired keys, cardinality and warnings. \
                    ALLOWED only means the declared keys satisfy the current JOIN policy; BLOCKED plans must not be executed. \
                    Paths are bounded to 3 hops per target and 3 candidates; truncated means alternatives may be omitted. \
                    Read the other participating tables' schemas and resolve business ambiguity before generating SQL.\
                    """)
    public ToolResultBo getTableSchema(
            @ToolParam(
                            name = "datasource_id",
                            description =
                                    "Datasource id. Optional only when exactly one datasource is"
                                            + " available.",
                            required = false)
                    Integer datasourceId,
            @ToolParam(name = "table_name", description = "The table name to query schema for")
                    String tableName,
            @ToolParam(
                            name = "target_tables",
                            description =
                                    "Optional 1 to 5 target tables in the same datasource. When"
                                        + " nonempty, also returns JOIN plans rooted at table_name."
                                        + " Omit or use an empty list for schema only.",
                            required = false)
                    List<String> targetTables,
            ToolCallContext ctx) {
        return toolExceptionMapper.runResult(
                () -> {
                    var user = permissions.require(ctx.userId(), PermissionEnum.DATA_SCHEMA_READ);
                    DatasourcePo datasource = datasourceResolver.resolve(ctx, datasourceId);

                    var scope = dataPermissions.loadScope(user, datasource.getId());
                    String authorizedTable = scope.requireTable(tableName);
                    List<ColumnPromptResponse> columns =
                            columnSemanticService
                                    .getMergedTableSchema(datasource.getId(), authorizedTable)
                                    .stream()
                                    .filter(c -> scope.canColumn(authorizedTable, c.name()))
                                    .toList();
                    String schema =
                            TableSchemaConverter.formatTableSchema(authorizedTable, columns);
                    if (targetTables != null && !targetTables.isEmpty()) {
                        var plans =
                                joinPaths.findPaths(
                                        datasource, authorizedTable, targetTables, scope);
                        schema +=
                                "\nJOIN plans:\n"
                                        + io.agentscope.core.util.JsonUtils.getJsonCodec()
                                                .toJson(plans);
                    }
                    return new ToolResultBo(
                            schema + ToolCallConstants.METRIC_CALIBER_REMINDER,
                            Map.of(
                                    "datasourceId", datasource.getId(),
                                    "datasourceName", datasource.getName()));
                });
    }
}
