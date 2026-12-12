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
package io.github.malonetalk.model.bo;

import io.github.malonetalk.agent.datasource.QueryResult;
import lombok.Builder;

/** Internal query data. New conversation metadata contains only its external result reference. */
@Builder(toBuilder = true)
public record QuerySnapshotBo(
        String resultId,
        String originalSql,
        QueryResult result,
        SqlToolMetadataBo source,
        String queriedAt,
        String sourceResultId,
        String code,
        String expiresAt) {
    public static final String METADATA_KEY = "querySnapshot";
}
