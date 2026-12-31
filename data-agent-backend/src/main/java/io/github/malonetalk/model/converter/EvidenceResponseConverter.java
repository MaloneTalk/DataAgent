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

import io.github.malonetalk.model.bo.AnswerProvenanceBo.DataEvidenceBo;
import io.github.malonetalk.model.bo.AnswerProvenanceBo.DatasourceUse;
import io.github.malonetalk.model.bo.AnswerProvenanceBo.SqlFeedbackBo;
import io.github.malonetalk.model.bo.AnswerProvenanceBo.SqlUse;
import io.github.malonetalk.model.vo.AnswerProvenanceVo;
import io.github.malonetalk.model.vo.AnswerProvenanceVo.DataEvidenceVo;
import io.github.malonetalk.model.vo.AnswerProvenanceVo.SqlFeedbackVo;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface EvidenceResponseConverter {
    DataEvidenceVo toVo(DataEvidenceBo evidence);

    @Mapping(target = "updatedAt", expression = "java(feedback.updatedAt().orElse(null))")
    SqlFeedbackVo toVo(SqlFeedbackBo feedback);

    /** 每个快照独立验权，响应只展示去重后的数据源，不公开内部快照引用。 */
    default List<AnswerProvenanceVo.DatasourceUse> datasources(List<DatasourceUse> sources) {
        return sources.stream().map(this::toSource).distinct().toList();
    }

    AnswerProvenanceVo.DatasourceUse toSource(DatasourceUse source);

    @Mapping(
            target = "executedSql",
            expression =
                    "java(ResultSnapshotConverter.displaySql(sql.executedSql(),"
                            + " sql.filteredResultId() != null))")
    AnswerProvenanceVo.SqlUse toSqlUse(SqlUse sql);
}
