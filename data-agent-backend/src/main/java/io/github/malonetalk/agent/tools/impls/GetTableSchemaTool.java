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
import io.github.malonetalk.annotation.RequirePermission;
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
    @RequirePermission(value = PermissionEnum.DATA_SCHEMA_READ, userId = "#ctx.userId()")
    @Tool(
            name = "get_table_schema",
            converter = ToolResultBoConverter.class,
            description =
                    """
                    读取指定表已同步的语义字段定义，包括列名、物理类型、语义类型、主键标记、索引提示和列说明；生成 SQL 前先读取。
                    此工具不读取真实数据行、不执行统计。真实数据通过 preview_data 查询，文本最多展示前100行，Result ID 引用保存的有界快照。
                    多表 SQL 以指标来源主表作为 table_name，提供 target_tables 获取候选 JOIN 方案，包括中间表、完整配对键、基数和警告。
                    ALLOWED 只表示声明键满足当前 JOIN 规则，执行时仍重新鉴权；BLOCKED 的方案不能执行。
                    每个目标最多搜索3跳、返回3个候选；truncated=true 表示可能遗漏其他路径，不等于没有关联。
                    读取方案中其他参与表的字段，结合粒度、基数和业务口径消除歧义后再生成 SQL；不能凭路径长度猜测业务关系。
                    """)
    public ToolResultBo getTableSchema(
            @ToolParam(
                            name = "datasource_id",
                            description = "数据源ID；仅当本会话恰有一个可用数据源时可以省略。",
                            required = false)
                    Integer datasourceId,
            @ToolParam(name = "table_name", description = "当前要读取字段定义的表名；搜索多表连接方案时作为已确认粒度的来源主表。")
                    String tableName,
            @ToolParam(
                            name = "target_tables",
                            description =
                                    "可选的同数据源目标表列表，1至5个；非空时返回从 table_name 出发的候选连接方案。省略或空列表只读取字段定义。",
                            required = false)
                    List<String> targetTables,
            ToolCallContext ctx) {
        return toolExceptionMapper.runResult(
                () -> {
                    var user = permissions.user(ctx.userId());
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
