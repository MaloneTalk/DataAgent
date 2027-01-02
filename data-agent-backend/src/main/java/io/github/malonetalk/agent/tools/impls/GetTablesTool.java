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
public class GetTablesTool implements DataAgentTool {

    private final ToolDatasourceResolver datasourceResolver;
    private final SemanticSearchService search;

    @CliTool
    @RequirePermission(value = PermissionEnum.DATA_SCHEMA_READ, userId = "#ctx.userId()")
    @Tool(
            name = "get_tables",
            converter = ToolResultBoConverter.class,
            description =
                    """
                    按业务词检索可见表和视图，依据表名、说明、粒度、领域和字段。items 返回相关表及 matchedColumns，truncated=true 时可细化关键词。
                    省略 hint 和 top_k 浏览表目录。核对每行代表什么，字段、业务键和关联用 get_table_schema 查询。
                    """)
    public ToolResultBo getTables(
            @ToolParam(
                            name = "datasource_id",
                            description = "数据源ID；仅当本会话恰有一个可用数据源时可以省略。",
                            required = false)
                    Integer datasourceId,
            @ToolParam(
                            name = "domains",
                            description = "可选的领域名称列表；仅返回这些领域内有权访问的表。省略或空列表表示不按领域筛选。",
                            required = false)
                    List<String> domains,
            @ToolParam(
                            name = "hint",
                            description = "业务词用空格分隔，例如 新用户 首单 地区。最多 256 字符和 32 个词。",
                            required = false)
                    String hint,
            @ToolParam(
                            name = "top_k",
                            description = "仅检索时指定，返回 1 至 20 张候选表，默认 5。",
                            required = false)
                    Integer topK,
            ToolCallContext ctx) {
        return search.tables(
                datasourceResolver.resolveId(ctx, datasourceId),
                domains == null ? List.of() : domains,
                Optional.ofNullable(hint),
                Optional.ofNullable(topK),
                ctx);
    }
}
