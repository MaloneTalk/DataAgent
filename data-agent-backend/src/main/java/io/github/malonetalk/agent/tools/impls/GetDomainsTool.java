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
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.helper.semantic.SemanticAvailabilityHelper;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.ToolResultBo;
import io.github.malonetalk.service.permission.DataPermissionService;
import io.github.malonetalk.service.permission.PermissionService;
import io.github.malonetalk.service.semantic.DomainService;
import io.github.malonetalk.service.semantic.SemanticMetadataQueryService;
import io.github.malonetalk.utils.SemanticUtils;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@AllArgsConstructor
public class GetDomainsTool implements DataAgentTool {
    private final SemanticMetadataQueryService semanticMetadata;

    private final PermissionService permissions;

    private final DomainService domainService;
    private final ToolDatasourceResolver datasourceResolver;
    private final DataPermissionService dataPermissions;
    private final ToolExceptionMapper toolExceptionMapper;

    @RestTool
    @RequirePermission(value = PermissionEnum.DATA_SCHEMA_READ, userId = "#ctx.userId()")
    @Tool(
            name = "get_domains",
            converter = ToolResultBoConverter.class,
            description =
                    """
                    列出指定数据源中当前用户可访问的数据领域名称及说明，供选择相关表的范围。
                    这是语义目录信息，不包含真实数据行或统计结果；选择领域后用 get_tables 了解表定义。
                    """)
    public ToolResultBo getDomains(
            @ToolParam(
                            name = "datasource_id",
                            description = "数据源ID；仅当本会话恰有一个可用数据源时可以省略。",
                            required = false)
                    Integer datasourceId,
            ToolCallContext ctx) {
        return toolExceptionMapper.runResult(
                () -> {
                    var user = permissions.user(ctx.userId());
                    var datasource = datasourceResolver.resolve(ctx, datasourceId);
                    var scope = dataPermissions.loadScope(user, datasource.getId());
                    var domains =
                            semanticMetadata.tables(datasource.getId()).stream()
                                    .filter(SemanticAvailabilityHelper::isTableAvailable)
                                    .filter(table -> scope.canTable(table.getTableName()))
                                    .map(table -> SemanticUtils.normalizeDomain(table.getDomain()))
                                    .collect(Collectors.toSet());
                    return new ToolResultBo(
                            io.agentscope.core.util.JsonUtils.getJsonCodec()
                                    .toJson(
                                            domainService.listDomainPrompts().stream()
                                                    .filter(
                                                            domain ->
                                                                    domains.contains(domain.name()))
                                                    .toList()),
                            Map.of(
                                    "datasourceId", datasource.getId(),
                                    "datasourceName", datasource.getName()));
                });
    }
}
