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
package io.github.malonetalk.model.bo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.Map;
import java.util.Set;
import lombok.Builder;

/** Stable metadata shared by SQL execution, table export and provenance reconstruction. */
@Builder
@JsonIgnoreProperties(ignoreUnknown = true)
public record SqlToolMetadataBo(
        Integer datasourceId,
        String datasourceName,
        String databaseName,
        String executedSql,
        Map<String, Set<String>> authorizedColumns,
        Integer rowScopeVersion,
        String rowScopeHash,
        Integer returnedRows,
        Boolean truncated) {
    public boolean rowFiltered() {
        return rowScopeHash != null && !AuthorizedSqlBo.ALL_ROWS.equals(rowScopeHash);
    }
}
