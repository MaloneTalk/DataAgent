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

import java.time.LocalDateTime;
import java.util.List;
import lombok.Builder;

@Builder
public record TableSemanticResponse(
        Integer id,
        String tableName,
        String objectType,
        String domain,
        String physicalTableDescription,
        String tableDescription,
        String dataGranularity,
        List<String> businessKeyColumns,
        String businessKeyInvalidReason,
        Boolean isVisible,
        Boolean hasPhysicalTable,
        String invalidReason,
        LocalDateTime updateTime) {}
