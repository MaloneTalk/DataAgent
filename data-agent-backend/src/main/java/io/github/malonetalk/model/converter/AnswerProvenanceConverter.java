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

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import io.github.malonetalk.model.bo.AnswerProvenanceBo;
import io.github.malonetalk.model.bo.AnswerProvenanceBo.DataEvidenceBo;
import io.github.malonetalk.model.bo.AnswerProvenanceBo.DatasourceUse;
import io.github.malonetalk.model.bo.AnswerProvenanceBo.MetricUse;
import io.github.malonetalk.model.bo.AnswerProvenanceBo.PythonUse;
import io.github.malonetalk.model.bo.AnswerProvenanceBo.SqlUse;
import io.github.malonetalk.model.bo.AnswerProvenanceBo.TableUse;
import io.github.malonetalk.model.bo.QuerySnapshotBo;
import io.github.malonetalk.model.po.AnswerProvenancePo;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class AnswerProvenanceConverter {

    private final ObjectMapper objectMapper;

    /** 受限来源按私有快照引用核验，不把隐藏条件或展示文案写入执行证据。 */
    public static SqlUse toSqlUse(String callId, Optional<String> sql, QuerySnapshotBo snapshot) {
        var source = snapshot.source();
        return SqlUse.builder()
                .callId(callId)
                .sql(sql.orElse(null))
                .executedSql(source.rowFiltered() ? null : source.executedSql())
                .filteredResultId(source.rowFiltered() ? snapshot.resultId() : null)
                .status("SUCCESS")
                .returnedRows(source.returnedRows())
                .truncated(Boolean.TRUE.equals(source.truncated()))
                .build();
    }

    public Optional<DataEvidenceBo> toEvidence(AnswerProvenancePo stored) {
        return toBo(stored)
                .map(
                        value ->
                                new DataEvidenceBo(
                                        stored.getAnswerId(), stored.getSessionId(), value));
    }

    /** 只裁剪本次响应，保留原始审计记录及分页位置。 */
    public DataEvidenceBo restricted(DataEvidenceBo record) {
        var detail =
                AnswerProvenanceBo.builder()
                        .status(record.evidence().status())
                        .datasources(List.of())
                        .sqlExecutions(List.of())
                        .metricReferences(List.of())
                        .pythonExecutions(List.of())
                        .tables(List.of())
                        .warnings(List.of("来源权限或历史口径无法核实，已隐藏本条证据详情。"))
                        .build();
        return new DataEvidenceBo(record.answerId(), record.sessionId(), detail);
    }

    public AnswerProvenancePo toPo(String sessionId, String answerId, AnswerProvenanceBo evidence) {
        AnswerProvenancePo provenance = new AnswerProvenancePo();
        provenance.setAnswerId(answerId);
        provenance.setSessionId(sessionId);
        provenance.setStatus(evidence.status());
        provenance.setDatasourcesJson(write(evidence.datasources()));
        provenance.setSqlExecutionsJson(write(evidence.sqlExecutions()));
        provenance.setMetricReferencesJson(write(evidence.metricReferences()));
        provenance.setPythonExecutionsJson(write(evidence.pythonExecutions()));
        provenance.setTablesJson(write(evidence.tables()));
        provenance.setWarningsJson(write(evidence.warnings()));
        return provenance;
    }

    public Optional<AnswerProvenanceBo> toBo(AnswerProvenancePo provenance) {
        try {
            return Optional.of(
                    AnswerProvenanceBo.builder()
                            .status(provenance.getStatus())
                            .datasources(
                                    readList(provenance.getDatasourcesJson(), DatasourceUse.class))
                            .sqlExecutions(
                                    readList(provenance.getSqlExecutionsJson(), SqlUse.class))
                            .metricReferences(
                                    readList(provenance.getMetricReferencesJson(), MetricUse.class))
                            .pythonExecutions(
                                    readList(provenance.getPythonExecutionsJson(), PythonUse.class))
                            .tables(readList(provenance.getTablesJson(), TableUse.class))
                            .warnings(readList(provenance.getWarningsJson(), String.class))
                            .build());
        } catch (JsonProcessingException e) {
            log.warn(
                    "Skipping invalid answer provenance: answerId={}, reason=invalid_metadata",
                    provenance.getAnswerId());
            return Optional.empty();
        }
    }

    private <T> List<T> readList(String json, Class<T> elementType) throws JsonProcessingException {
        var type = objectMapper.getTypeFactory().constructCollectionType(List.class, elementType);
        List<T> values = objectMapper.readValue(json, type);
        // JSON null 不是可核实的空列表，沿用损坏记录的处理方式，避免影响同页的其他证据。
        if (values == null || values.contains(null))
            throw MismatchedInputException.from(null, type, "Invalid evidence list");
        return values;
    }

    private String write(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot save answer provenance", e);
        }
    }
}
