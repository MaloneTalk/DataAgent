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
import io.github.malonetalk.model.bo.MetricLookupBo.Group;
import io.github.malonetalk.model.bo.MetricResolutionBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.po.MetricClarificationPo;
import io.github.malonetalk.utils.JsonUtils;
import io.github.malonetalk.utils.Sha256Utils;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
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

    /** 同一指标可出现在多组中，本次快照内只计算一次版本。 */
    public Pending toPending(MetricLookupBo lookup, long searchVersion) {
        var versions = new HashMap<Integer, MetricChoiceBo>();
        Function<MetricResolutionBo, MetricChoiceBo> choice =
                r -> versions.computeIfAbsent(r.root().getId(), id -> toChoice(r));
        return Pending.start(
                searchVersion,
                lookup.resolutions().stream().map(choice).toList(),
                lookup.conflicts().stream().map(group -> group.map(choice)).toList());
    }

    /** 空状态尚未绑定数据源，待选内容与确认标识在每次新选择时写入。 */
    public MetricClarificationPo initialState(ToolCallContext context) {
        var state = new MetricClarificationPo();
        state.setUserId(context.userId());
        state.setSessionId(context.sessionId());
        state.setCreatorId(context.userId().longValue());
        state.setUpdaterId(context.userId().longValue());
        return state;
    }

    public Map<Integer, MetricChoiceBo> versionsById(Map<Integer, MetricResolutionBo> available) {
        return available.values().stream()
                .map(this::toChoice)
                .collect(Collectors.toMap(MetricChoiceBo::id, Function.identity()));
    }

    public List<MetricResolutionBo> selectedDefinitions(
            Pending pending, Map<Integer, MetricResolutionBo> available) {
        return pending.selected().stream().map(choice -> available.get(choice.id())).toList();
    }

    public Group<MetricResolutionBo> currentGroup(
            Pending pending, Map<Integer, MetricResolutionBo> available) {
        return pending.groups().get(0).map(choice -> available.get(choice.id()));
    }

    public void setCandidates(MetricClarificationPo target, Pending pending) {
        target.setCandidatesJson(write(pending));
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
            // 旧单组会话沿用迁移时的初始版本，复核后再签发本组确认标识。
            var node = objectMapper.readTree(json);
            if (node.isArray()) {
                if (node.isEmpty()) return Pending.EMPTY;
                var group = objectMapper.treeToValue(node, MetricChoiceBo[].class);
                return new Pending(0, "", List.of(), List.of(new Group<>("", List.of(group))));
            }
            // 不完整的待选记录不能用于确认，交给业务层终止本轮。
            if (!node.hasNonNull("choiceId") || !node.hasNonNull("searchVersion"))
                return Pending.EMPTY;
            return objectMapper.treeToValue(node, Pending.class);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Cannot read metric candidates", exception);
        }
    }
}
