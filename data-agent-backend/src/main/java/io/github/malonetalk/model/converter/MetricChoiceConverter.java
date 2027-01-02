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
import io.github.malonetalk.model.bo.MetricChoiceBo.Snapshot;
import io.github.malonetalk.model.bo.MetricLookupBo;
import io.github.malonetalk.model.bo.MetricLookupBo.Group;
import io.github.malonetalk.model.bo.MetricResolutionBo;
import io.github.malonetalk.model.bo.MetricSearchBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.po.MetricClarificationPo;
import io.github.malonetalk.utils.JsonUtils;
import io.github.malonetalk.utils.MetricAliasUtils;
import io.github.malonetalk.utils.Sha256Utils;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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

    /** 只保存归一化摘要，不将用户原问题再复制到澄清记录中。 */
    public Optional<String> searchHash(MetricSearchBo search) {
        // 保留原句的历史摘要。目标数组按边界和顺序绑定，维度提示不能改变确认结果。
        if (!search.targets().isEmpty()) {
            return Optional.of(
                    Sha256Utils.sha256Hex(
                            ("TARGETS:" + write(search.targets()))
                                    .getBytes(StandardCharsets.UTF_8)));
        }
        return search.hint()
                .map(MetricAliasUtils::normalize)
                .map(hint -> Sha256Utils.sha256Hex(hint.getBytes(StandardCharsets.UTF_8)));
    }

    /** 同一指标可出现在多组中，本次快照内只计算一次版本。 */
    public Snapshot snapshot(MetricLookupBo lookup, MetricSearchBo search) {
        var versions = new HashMap<Integer, MetricChoiceBo>();
        var available = new HashMap<MetricChoiceBo, MetricResolutionBo>();
        Function<MetricResolutionBo, MetricChoiceBo> choice =
                r ->
                        versions.computeIfAbsent(
                                r.root().getId(),
                                id -> {
                                    var version = toChoice(r);
                                    available.put(version, r);
                                    return version;
                                });
        var selected = lookup.resolutions().stream().map(choice).toList();
        var groups = lookup.conflicts().stream().map(group -> group.map(choice)).toList();
        // 保留整轮命中摘要，逐组消费后仍能检查新增的可读候选和已选组的变化。
        var matchHash =
                Sha256Utils.sha256Hex(
                        write(List.of(selected, groups)).getBytes(StandardCharsets.UTF_8));
        var pending =
                new Pending(searchHash(search).orElseThrow(), matchHash, "", selected, groups);
        return new Snapshot(pending, available);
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

    /** 以完整候选版本定位可读定义，校验后可直接用原候选取回对应口径。 */
    public Map<MetricChoiceBo, MetricResolutionBo> byChoice(List<MetricResolutionBo> readable) {
        return readable.stream().collect(Collectors.toMap(this::toChoice, Function.identity()));
    }

    public Group<MetricResolutionBo> currentGroup(
            Pending pending, Map<MetricChoiceBo, MetricResolutionBo> available) {
        return pending.groups().get(0).map(available::get);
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
        if (json == null || json.isBlank()) return Pending.cancelRequest();
        try {
            var node = objectMapper.readTree(json);
            if (node.isArray()) {
                var choices = Arrays.asList(objectMapper.treeToValue(node, MetricChoiceBo[].class));
                return Pending.legacy(choices.stream().allMatch(this::valid) ? choices : List.of());
            }
            String hash = node.path("hintHash").asText("");
            if (!hash.isEmpty() && !hash.matches("[0-9a-f]{64}")) return Pending.cancelRequest();
            if (!node.hasNonNull("matchHash")
                    || !node.hasNonNull("choiceId")
                    || !node.path("groups").isArray()
                    || !node.path("selected").isArray()) return Pending.restart(hash);
            var pending = objectMapper.treeToValue(node, Pending.class);
            if (pending.hintHash() == null
                    || !pending.groups().stream().allMatch(this::validGroup)
                    || !pending.all().allMatch(this::valid)
                    || (!pending.groups().isEmpty() && pending.choiceId().isBlank()))
                return Pending.restart(hash);
            return pending;
        } catch (JsonProcessingException exception) {
            // 无法还原原候选时保留阻塞，由用户显式取消。
            return Pending.cancelRequest();
        }
    }

    private boolean validGroup(Group<MetricChoiceBo> group) {
        return group != null
                && group.term() != null
                && group.overlaps() != null
                && group.overlaps().isEmpty()
                && group.candidates() != null
                && !group.candidates().isEmpty();
    }

    private boolean valid(MetricChoiceBo choice) {
        return choice != null
                && choice.id() != null
                && choice.metricKey() != null
                && !choice.metricKey().isBlank()
                && choice.definitionHash() != null
                && !choice.definitionHash().isBlank();
    }
}
