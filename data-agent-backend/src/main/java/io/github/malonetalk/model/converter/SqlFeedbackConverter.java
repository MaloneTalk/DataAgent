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
package io.github.malonetalk.model.converter;

import io.github.malonetalk.enums.SqlFeedbackVote;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.AnswerProvenanceBo.DataEvidenceBo;
import io.github.malonetalk.model.bo.AnswerProvenanceBo.SqlFeedbackBo;
import io.github.malonetalk.model.dto.SqlFeedbackRequest;
import io.github.malonetalk.model.po.SqlFeedbackPo;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring")
public interface SqlFeedbackConverter {

    @BeanMapping(unmappedTargetPolicy = ReportingPolicy.IGNORE)
    SqlFeedbackPo toPo(SqlFeedbackRequest request, int userId);

    default SqlFeedbackVote parseVote(String value) {
        return Arrays.stream(SqlFeedbackVote.values())
                .filter(vote -> vote.name().equals(value))
                .findFirst()
                .orElseThrow(
                        () ->
                                BusinessErrorBuilder.forType(ErrorType.SQL_FEEDBACK_INVALID_VOTE)
                                        .toException());
    }

    default SqlFeedbackBo toBo(SqlFeedbackPo stored) {
        return stored.getVote() == SqlFeedbackVote.NONE
                ? SqlFeedbackBo.NONE
                : new SqlFeedbackBo(stored.getVote(), Optional.ofNullable(stored.getUpdateTime()));
    }

    /** 只组装通过来源授权且可唯一定位的调用，不能通过评价数量暴露已隐藏的查询。 */
    default DataEvidenceBo withFeedback(
            DataEvidenceBo row,
            boolean ownSession,
            boolean sourcesVerified,
            Set<String> callIds,
            List<SqlFeedbackPo> votes) {
        Map<String, SqlFeedbackBo> feedback = new HashMap<>();
        callIds.forEach(id -> feedback.put(id, SqlFeedbackBo.NONE));
        for (var vote : votes) {
            if (row.sessionId().equals(vote.getSessionId())) {
                feedback.replace(vote.getCallId(), toBo(vote));
            }
        }
        return new DataEvidenceBo(
                row.answerId(),
                row.sessionId(),
                row.evidence(),
                ownSession,
                sourcesVerified,
                feedback);
    }
}
