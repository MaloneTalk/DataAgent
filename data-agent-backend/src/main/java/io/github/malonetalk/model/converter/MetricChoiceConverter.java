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
import io.github.malonetalk.model.bo.MetricChoiceBo.Pending;
import io.github.malonetalk.model.bo.MetricLookupBo;
import io.github.malonetalk.model.bo.MetricResolutionBo;
import io.github.malonetalk.model.po.MetricClarificationPo;
import io.github.malonetalk.utils.JsonUtils;
import io.github.malonetalk.utils.Sha256Utils;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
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

    public Pending toPending(MetricLookupBo lookup) {
        return new Pending(
                lookup.resolutions().stream().map(this::toChoice).toList(),
                lookup.conflicts().stream()
                        .map(group -> group.stream().map(this::toChoice).toList())
                        .toList());
    }

    /** 按原编号重建可读候选，不能把复用同一 key 的新指标当作原候选。 */
    public MetricLookupBo restore(Pending pending, List<MetricResolutionBo> readable) {
        var byId = readable.stream().collect(Collectors.toMap(r -> r.root().getId(), r -> r));
        var selected = new ArrayList<MetricResolutionBo>();
        var groups = new ArrayList<List<MetricResolutionBo>>();
        for (var group : pending.groups()) {
            var available =
                    group.stream().map(c -> byId.get(c.id())).filter(Objects::nonNull).toList();
            if (!available.isEmpty()) groups.add(available);
        }
        // 已选口径变化必须重新确认，不能随最后一组无条件写入新版本。
        for (var choice : pending.selected()) {
            var resolved = byId.get(choice.id());
            if (resolved == null) continue;
            if (choice.equals(toChoice(resolved))) selected.add(resolved);
            else groups.add(List.of(resolved));
        }
        return groups.isEmpty()
                ? MetricLookupBo.notFound(List.of())
                : MetricLookupBo.ambiguous(selected, groups);
    }

    public void setCandidates(MetricClarificationPo target, Pending pending) {
        // 单组会话沿用原数组格式，多组才需要额外的进度信息。
        target.setCandidatesJson(
                write(
                        pending.selected().isEmpty() && pending.groups().size() == 1
                                ? pending.current()
                                : pending));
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

    public Pending read(String json) {
        try {
            if (!json.stripLeading().startsWith("["))
                return objectMapper.readValue(json, Pending.class);
            var group = objectMapper.readValue(json, new TypeReference<List<MetricChoiceBo>>() {});
            return new Pending(List.of(), group.isEmpty() ? List.of() : List.of(group));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Cannot read metric candidates", exception);
        }
    }
}
