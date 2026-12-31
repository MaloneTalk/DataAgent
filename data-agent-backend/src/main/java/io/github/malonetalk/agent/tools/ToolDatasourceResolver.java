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
package io.github.malonetalk.agent.tools;

import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorHints;
import io.github.malonetalk.exception.ErrorMessages;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.service.datasource.DatasourceQueryService;
import io.github.malonetalk.service.permission.DataPermissionService;
import io.github.malonetalk.service.permission.PermissionService;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Resolves the datasource selected for one tool call and re-checks live permissions. */
@Component
@RequiredArgsConstructor
public class ToolDatasourceResolver {

    private final PermissionService permissions;
    private final DataPermissionService dataPermissions;
    private final DatasourceQueryService datasources;

    public DatasourcePo resolve(ToolCallContext ctx, Integer requestedDatasourceId) {
        var datasourceId = resolveId(ctx, requestedDatasourceId);
        var user = permissions.user(ctx.userId());
        return dataPermissions.requireActiveDatasource(user, datasourceId, ctx.datasourceIds());
    }

    /** 仅补齐省略的 ID，调用方在业务事务内校验会话范围和实时权限。 */
    public Integer resolveId(ToolCallContext ctx, Integer requestedDatasourceId) {
        Integer datasourceId = requestedDatasourceId;
        if (datasourceId == null && ctx.datasourceIds().size() == 1) {
            datasourceId = ctx.datasourceIds().get(0);
        }
        if (datasourceId == null) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message(ErrorMessages.TOOL_DATASOURCE_REQUIRED)
                    .hint(ErrorHints.TOOL_DATASOURCE_REQUIRED)
                    .toException();
        }
        return datasourceId;
    }

    public List<DatasourcePo> accessible(ToolCallContext ctx) {
        var user = permissions.user(ctx.userId());
        Set<Integer> accessible = dataPermissions.accessibleDatasourceIds(user);
        Set<Integer> allowed = new HashSet<>(ctx.datasourceIds());
        allowed.retainAll(accessible);
        return datasources.findActiveByIds(allowed);
    }
}
