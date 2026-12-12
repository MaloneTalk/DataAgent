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
package io.github.malonetalk.spi;

import io.github.malonetalk.model.bo.DataPermissionScopeBo;
import io.github.malonetalk.model.po.CsvImportPo;
import io.github.malonetalk.model.po.DatasourcePo;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Source publication boundary shared by schema, semantic and SQL readers. Publication readiness
 * only narrows the caller's permissions; it never grants access to an otherwise forbidden table.
 */
public interface TableAvailabilityPolicy {
    boolean managed(DatasourcePo datasource);

    Set<String> readyTableNames(DatasourcePo datasource);

    DataPermissionScopeBo restrict(DatasourcePo datasource, DataPermissionScopeBo scope);

    /** Captures readiness for one read operation; do not cache across import state transitions. */
    Predicate<String> readyFilter(DatasourcePo datasource);

    void requireReady(DatasourcePo datasource, String table);

    /** Allows the publisher to inspect its current SYNCING attempt before it becomes READY. */
    void requireImportTable(DatasourcePo datasource, CsvImportPo task);
}
