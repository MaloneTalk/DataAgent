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

import io.github.malonetalk.enums.SqlFeedbackVote;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.Builder;
import lombok.With;

@Builder
public record AnswerProvenanceBo(
        String status,
        List<DatasourceUse> datasources,
        List<SqlUse> sqlExecutions,
        List<MetricUse> metricReferences,
        List<PythonUse> pythonExecutions,
        List<TableUse> tables,
        List<String> warnings) {

    /** 反馈按调用 ID 关联到可见证据，不参与回答续接和原始 SQL 证据的序列化。 */
    public record DataEvidenceBo(
            String answerId,
            String sessionId,
            AnswerProvenanceBo evidence,
            boolean ownSession,
            boolean sourcesVerified,
            Map<String, SqlFeedbackBo> sqlFeedback) {
        public DataEvidenceBo(String answerId, String sessionId, AnswerProvenanceBo evidence) {
            this(answerId, sessionId, evidence, false, false, Map.of());
        }
    }

    public record SqlFeedbackBo(SqlFeedbackVote vote, Optional<LocalDateTime> updatedAt) {
        public static final SqlFeedbackBo NONE =
                new SqlFeedbackBo(SqlFeedbackVote.NONE, Optional.empty());
    }

    /** resultId 只在内部证据中保存，供历史详情按当前授权重新检查。 */
    public record DatasourceUse(Integer id, String name, String databaseName, String resultId) {}

    /** 受限查询只在内部证据中记录 filteredResultId，实际执行模板留在私有快照。 */
    @Builder
    public record SqlUse(
            String callId,
            String sql,
            String executedSql,
            String filteredResultId,
            String status,
            Integer returnedRows,
            Boolean truncated) {}

    public enum MetricStage {
        RESOLVED,
        EXECUTED,
        REUSED
    }

    /** definitionHash 对应 rootKey 的完整依赖闭包，历史记录新增字段可为空。 */
    public record MetricUse(
            String key,
            String name,
            String measureExpr,
            String filters,
            Integer datasourceId,
            String rootKey,
            String definitionHash,
            String timeField,
            String resultMultiplier,
            @With MetricStage stage,
            String comparison,
            @With String callId) {}

    public record PythonUse(String callId, String code, String status, String resultId) {}

    public record TableUse(
            String name,
            String objectType,
            String domain,
            String description,
            List<ColumnUse> columns) {}

    public record ColumnUse(String name, String description) {}
}
