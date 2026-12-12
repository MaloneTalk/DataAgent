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

import io.github.malonetalk.enums.LogicalTableRelationType;
import io.github.malonetalk.model.vo.BaseVo;
import java.time.LocalDateTime;
import java.util.List;
import lombok.Builder;

@Builder
public record LogicalTableRelationResponse(
        Integer id,
        Integer datasourceId,
        String source,
        String sourceTableName,
        List<String> sourceColumnNames,
        String targetTableName,
        List<String> targetColumnNames,
        LogicalTableRelationType relationType,
        String description,
        Boolean enabled,
        String invalidReason,
        List<String> forwardJoinWarnings,
        List<String> reverseJoinWarnings,
        LocalDateTime createTime,
        LocalDateTime updateTime)
        implements BaseVo {}
