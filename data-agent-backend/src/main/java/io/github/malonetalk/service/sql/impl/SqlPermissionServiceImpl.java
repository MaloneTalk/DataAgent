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
package io.github.malonetalk.service.sql.impl;

import static io.github.malonetalk.utils.SemanticUtils.normalizeIdentifier;

import io.github.malonetalk.annotation.RequirePermission;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.helper.semantic.SemanticAvailabilityHelper;
import io.github.malonetalk.model.bo.AuthorizedSqlBo;
import io.github.malonetalk.model.converter.RowPermissionConverter;
import io.github.malonetalk.model.po.ColumnInfo;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.service.permission.DataPermissionService;
import io.github.malonetalk.service.permission.PermissionService;
import io.github.malonetalk.service.semantic.SemanticMetadataQueryService;
import io.github.malonetalk.service.sql.SqlPermissionService;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import net.sf.jsqlparser.statement.select.Select;
import org.springframework.stereotype.Service;

/** Restrict every physical source to a projection of authorized columns before execution. */
@Service
@RequiredArgsConstructor
public class SqlPermissionServiceImpl implements SqlPermissionService {
    private final SemanticMetadataQueryService semanticMetadata;
    private final PermissionService permissions;
    private final DataPermissionService data;
    private final RowPermissionConverter rowConverter;

    @Override
    @RequirePermission(value = PermissionEnum.ANALYSIS_SQL_EXECUTE, userId = "#userId")
    public AuthorizedSqlBo authorize(Integer userId, DatasourcePo datasource, Select select) {
        return authorize(userId, datasource, select, Map.of());
    }

    @Override
    @RequirePermission(value = PermissionEnum.ANALYSIS_SQL_EXECUTE, userId = "#userId")
    public AuthorizedSqlBo authorize(
            Integer userId,
            DatasourcePo datasource,
            Select select,
            Map<String, Set<String>> previousColumns) {
        var user = permissions.user(userId);
        var scope = data.loadSqlScope(user, datasource.getId());
        if (scope.unrestricted()) {
            var columns =
                    semanticMetadata.columns(datasource.getId()).stream()
                            .filter(SemanticAvailabilityHelper::hasPhysicalColumn)
                            .collect(Collectors.groupingBy(c -> c.getTableName()));
            return new AuthorizedSqlBo(select, columnSnapshot(columns));
        }
        if (scope.tables().isEmpty()) throw denied();
        SqlProjectionAuthorizer inspector =
                new SqlProjectionAuthorizer(
                        semanticMetadata, scope, datasource, previousColumns, user);
        inspector.authorize(select);
        return new AuthorizedSqlBo(
                select,
                columnSnapshot(inspector.visibleColumns()),
                inspector.parameters(),
                rowConverter.rowScopeHash(datasource.getId(), inspector.appliedRows()));
    }

    private Map<String, Set<String>> columnSnapshot(Map<String, List<ColumnInfo>> columns) {
        return columns.entrySet().stream()
                .collect(
                        Collectors.toUnmodifiableMap(
                                entry -> normalizeIdentifier(entry.getKey()),
                                entry ->
                                        entry.getValue().stream()
                                                .map(c -> normalizeIdentifier(c.getColumnName()))
                                                .collect(Collectors.toUnmodifiableSet())));
    }

    private BusinessException denied() {
        return BusinessErrorBuilder.forType(ErrorType.FORBIDDEN)
                .message("SQL references inaccessible data.")
                .toException();
    }
}
