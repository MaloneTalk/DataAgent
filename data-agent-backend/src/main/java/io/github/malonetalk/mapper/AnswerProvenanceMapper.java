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
package io.github.malonetalk.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.github.malonetalk.model.po.AnswerProvenancePo;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface AnswerProvenanceMapper extends AuditableMapper<AnswerProvenancePo> {

    default AnswerProvenancePo selectForUpdateBySessionIdAndAnswerId(
            String sessionId, String answerId) {
        return selectOne(
                Wrappers.<AnswerProvenancePo>lambdaQuery()
                        .eq(AnswerProvenancePo::getSessionId, sessionId)
                        .eq(AnswerProvenancePo::getAnswerId, answerId)
                        .last("FOR UPDATE"));
    }

    default IPage<AnswerProvenancePo> selectPage(
            IPage<AnswerProvenancePo> page,
            String sessionId,
            String answerId,
            List<String> sessionIds) {
        return selectPage(
                page,
                Wrappers.<AnswerProvenancePo>lambdaQuery()
                        .eq(sessionId != null, AnswerProvenancePo::getSessionId, sessionId)
                        .eq(answerId != null, AnswerProvenancePo::getAnswerId, answerId)
                        .in(sessionIds != null, AnswerProvenancePo::getSessionId, sessionIds)
                        .orderByDesc(AnswerProvenancePo::getAnswerId));
    }

    default int updateBySessionIdAndAnswerId(AnswerProvenancePo provenance) {
        return update(
                provenance,
                Wrappers.<AnswerProvenancePo>lambdaQuery()
                        .eq(AnswerProvenancePo::getSessionId, provenance.getSessionId())
                        .eq(AnswerProvenancePo::getAnswerId, provenance.getAnswerId()));
    }

    default int deleteBySessionId(String sessionId) {
        return delete(
                Wrappers.<AnswerProvenancePo>lambdaQuery()
                        .eq(AnswerProvenancePo::getSessionId, sessionId));
    }
}
