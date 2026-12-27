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
package io.github.malonetalk.service.permission.impl;

import io.github.malonetalk.mapper.RoleHiddenColumnMapper;
import io.github.malonetalk.mapper.RoleRowPermissionMapper;
import io.github.malonetalk.mapper.RoleTablePermissionMapper;
import io.github.malonetalk.service.permission.TablePermissionCleanupService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;

@Service
@Order(0)
@RequiredArgsConstructor
public class TablePermissionCleanupServiceImpl implements TablePermissionCleanupService {
    private final RoleTablePermissionMapper tablePermissions;
    private final RoleHiddenColumnMapper hiddenColumns;
    private final RoleRowPermissionMapper rowPermissions;

    @Override
    public void removeMetadata(Integer datasourceId, String tableName) {
        tablePermissions.deleteImportedTable(datasourceId, tableName);
        hiddenColumns.deleteImportedTable(datasourceId, tableName);
        rowPermissions.deleteImportedTable(datasourceId, tableName);
    }
}
