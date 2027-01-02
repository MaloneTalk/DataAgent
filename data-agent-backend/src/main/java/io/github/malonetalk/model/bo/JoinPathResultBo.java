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

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.github.malonetalk.enums.LogicalTableRelationType;
import io.github.malonetalk.model.po.ColumnInfo;
import java.util.List;
import lombok.Builder;

/** Agent-facing relation plans; ALLOWED refers only to the current JOIN policy. */
@Builder
public record JoinPathResultBo(
        LookupStatus status,
        String baseTable,
        List<String> targetTables,
        List<Candidate> candidates,
        @JsonIgnore int maxHops,
        boolean truncated) {

    public enum LookupStatus {
        FOUND,
        NOT_FOUND_WITHIN_LIMITS
    }

    public enum JoinPolicyStatus {
        ALLOWED,
        BLOCKED
    }

    @Builder
    public record Candidate(
            List<TableContext> tables,
            List<String> intermediateTables,
            List<JoinStep> joins,
            JoinPolicyStatus joinPolicyStatus,
            List<String> warnings) {}

    @Builder
    public record TableContext(
            @JsonIgnore Integer id,
            String name,
            String objectType,
            String description,
            String dataGranularity) {}

    @Builder
    public record JoinStep(
            @JsonIgnore Integer relationId,
            @JsonIgnore Integer fromTableId,
            @JsonIgnore Integer toTableId,
            String fromTable,
            String toTable,
            List<ColumnPair> columnPairs,
            LogicalTableRelationType cardinality,
            String description) {}

    public record ColumnPair(String from, String to) {}

    /** 编译使用的唯一连接方案，列仅来自当前可访问的主表和选中路径。 */
    public record Resolved(List<JoinStep> joins, List<ColumnInfo> columns) {}

    public record SearchResult(List<List<JoinStep>> plans, boolean truncated) {}
}
