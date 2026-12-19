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
package io.github.malonetalk.model.converter;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.malonetalk.model.bo.MetricChoiceBo;
import io.github.malonetalk.model.bo.MetricResolutionBo;
import io.github.malonetalk.model.po.MetricClarificationPo;
import io.github.malonetalk.utils.JsonUtils;
import io.github.malonetalk.utils.Sha256Utils;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class MetricChoiceConverter {
    private final ObjectMapper objectMapper;
    private final MetricConverter metrics;
    private final JsonUtils json;

    /** 澄清与拆解使用相同的闭包版本，保持已有候选快照的序列化顺序。 */
    public String definitionHash(MetricResolutionBo resolution) {
        var definition =
                Arrays.asList(
                        resolution.metrics().stream().map(metrics::toDefinitionSnapshot).toList(),
                        resolution.tableName().orElse(null));
        return Sha256Utils.sha256Hex(json.toJson(definition).getBytes(StandardCharsets.UTF_8));
    }

    public MetricChoiceBo toChoice(MetricResolutionBo resolution) {
        var root = resolution.root();
        return new MetricChoiceBo(root.getId(), root.getMetricKey(), definitionHash(resolution));
    }

    /** 旧会话没有已读版本，需要先读取口径。数据源和规范 key 共同定位，值还包含指标 ID 和闭包哈希。 */
    public Map<String, MetricChoiceBo> readVersions(String versions) {
        if (versions == null) return new LinkedHashMap<>();
        try {
            return objectMapper.readValue(
                    versions, new TypeReference<Map<String, MetricChoiceBo>>() {});
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot read metric versions", e);
        }
    }

    /** 候选列表和已读版本表使用同一套会话 JSON 编解码规则。 */
    public void setCandidates(MetricClarificationPo target, List<MetricChoiceBo> candidates) {
        target.setCandidatesJson(write(candidates));
    }

    public void setVersions(MetricClarificationPo target, Map<String, MetricChoiceBo> versions) {
        target.setResolvedMetricsJson(write(versions));
    }

    private String write(Object state) {
        try {
            return objectMapper.writeValueAsString(state);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Cannot save metric clarification state", exception);
        }
    }

    public List<MetricChoiceBo> read(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<List<MetricChoiceBo>>() {});
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Cannot read metric candidates", exception);
        }
    }
}
