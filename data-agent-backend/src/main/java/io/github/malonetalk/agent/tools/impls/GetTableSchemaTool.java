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
import io.github.malonetalk.agent.tools.ToolDatasourceResolver;
import io.github.malonetalk.agent.tools.ToolResultBoConverter;
import io.github.malonetalk.annotation.CliTool;
import io.github.malonetalk.annotation.RequirePermission;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.ToolResultBo;
import io.github.malonetalk.service.tool.SemanticSearchService;
import io.github.malonetalk.spi.DataAgentTool;
import java.util.List;
import java.util.Optional;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@AllArgsConstructor
public class GetTableSchemaTool implements DataAgentTool {

    private final ToolDatasourceResolver datasourceResolver;
    private final SemanticSearchService search;

    @CliTool
    @RequirePermission(value = PermissionEnum.DATA_SCHEMA_READ, userId = "#ctx.userId()")
    @Tool(
            name = "get_table_schema",
            converter = ToolResultBoConverter.class,
            description =
                    """
                    读取可见字段的类型、语义、主键和说明。hint 搜索字段时另保留可见主键、业务键和方案中的主表连接键。业务唯一键是管理员声明，不能当作已验证的唯一性保证。
                    不传 hint、top_k 和 target_tables 时还会列出可见的出向关系。传 target_tables 查询 JOIN 方案，每目标最多 3 跳，最多返回 3 个方案。truncated=true 表示可能还有其他路径。
                    只使用 ALLOWED 方案，核对参与表和中间表的粒度与基数，按顺序使用全部配对键。执行时会重新授权。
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
            @ToolParam(
                            name = "hint",
                            description = "按字段名或说明检索，多个业务词用空格分隔，最多 256 字符和 32 个词。",
                            required = false)
                    String hint,
            @ToolParam(
                            name = "top_k",
                            description = "仅检索时指定，返回 1 至 50 个匹配字段，默认 12。",
                            required = false)
                    Integer topK,
            ToolCallContext ctx) {
        return search.schema(
                datasourceResolver.resolveId(ctx, datasourceId),
                tableName,
                targetTables == null ? List.of() : targetTables,
                Optional.ofNullable(hint),
                Optional.ofNullable(topK),
                ctx);
    }
}
