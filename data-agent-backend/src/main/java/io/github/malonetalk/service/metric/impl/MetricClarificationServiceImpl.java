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
package io.github.malonetalk.service.metric.impl;

import static io.github.malonetalk.common.SemanticConstants.METRIC_CANDIDATE_DISPLAY_LIMIT;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.github.malonetalk.enums.MetricDefinitionType;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.mapper.MetricClarificationMapper;
import io.github.malonetalk.model.bo.MetricChoiceBo;
import io.github.malonetalk.model.bo.MetricInfoBo;
import io.github.malonetalk.model.bo.MetricLookupBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.ToolResultBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.converter.MetricChoiceConverter;
import io.github.malonetalk.model.converter.MetricConverter;
import io.github.malonetalk.model.converter.MetricPromptConverter;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.model.po.MetricClarificationPo;
import io.github.malonetalk.service.metric.MetricClarificationService;
import io.github.malonetalk.service.metric.MetricDefinitionService;
import io.github.malonetalk.service.metric.MetricQueryService;
import io.github.malonetalk.service.permission.DataPermissionService;
import io.github.malonetalk.service.permission.PermissionService;
import io.github.malonetalk.spi.cli.MetricClarificationPort;
import io.github.malonetalk.utils.MetricAliasUtils;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** A model-generated key cannot acknowledge a choice; only a client/user reply can. */
@Service
@RequiredArgsConstructor
public class MetricClarificationServiceImpl
        implements MetricClarificationService, MetricClarificationPort {
    private final MetricClarificationMapper mapper;
    private final MetricQueryService metrics;
    private final MetricDefinitionService definitions;
    private final MetricChoiceConverter converter;
    private final MetricConverter metricConverter;
    private final MetricPromptConverter prompts;
    private final PermissionService permissions;
    private final DataPermissionService dataPermissions;

    @Transactional
    @Override
    public void clearSession(String sessionId) {
        mapper.update(
                Wrappers.<MetricClarificationPo>lambdaUpdate()
                        .eq(MetricClarificationPo::getSessionId, sessionId)
                        .set(MetricClarificationPo::getCandidatesJson, "[]")
                        .set(MetricClarificationPo::getConfirmedMetricKey, "")
                        .set(MetricClarificationPo::getQuestionToolCallId, ""));
    }

    @Transactional(isolation = Isolation.REPEATABLE_READ)
    @Override
    public ToolResultBo lookup(
            ToolCallContext context,
            DatasourcePo datasource,
            UserContextBo user,
            Optional<String> metricKey,
            Optional<String> hint) {
        var lookup = lookup(context, datasource.getId(), user, metricKey, hint);
        var metric = lookup.resolvedMetric();
        if (metric.isEmpty()
                || metric.get().getSourceTableId().isEmpty()
                        && metric.get().getDefinitionType() != MetricDefinitionType.FORMULA) {
            return metricConverter.toToolResult(lookup, datasource);
        }
        var resolution =
                definitions.resolveAuthorized(
                        datasource.getId(), metric.get().getMetricKey(), user);
        return metricConverter.toToolResult(
                lookup, datasource, prompts.formatDefinition(resolution), resolution.metrics());
    }

    private MetricLookupBo lookup(
            ToolCallContext context,
            Integer datasourceId,
            UserContextBo user,
            Optional<String> metricKey,
            Optional<String> hint) {
        if (metricKey.filter(value -> !value.isBlank()).isEmpty()
                && hint.filter(value -> !value.isBlank()).isEmpty()) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("metric_key 和 hint 至少填写一项")
                    .toException();
        }
        MetricClarificationPo state = lockState(context);
        if (!converter.read(state.getCandidatesJson()).isEmpty()) {
            return resolvePending(state, datasourceId, user, metricKey);
        }
        var lookup = metrics.lookupCaliber(datasourceId, metricKey, hint);
        return lookup.requiresClarification()
                ? registerCandidates(state, datasourceId, user, lookup)
                : lookup;
    }

    /** 候选已存在时只接受用户确认的 key，模型自身给出的 key 不能解除澄清阻塞。 */
    private MetricLookupBo resolvePending(
            MetricClarificationPo state,
            Integer datasourceId,
            UserContextBo user,
            Optional<String> metricKey) {
        if (!datasourceId.equals(state.getDatasourceId())) throw required();
        List<MetricInfoBo> pending = refreshPending(state, user);
        if (pending.isEmpty()) return noCandidates();
        if (metricKey
                .filter(key -> key.strip().equalsIgnoreCase(state.getConfirmedMetricKey()))
                .isEmpty()) return prompts.toCandidateLookup(pending, true);
        var selected =
                pending.stream()
                        .filter(
                                candidate ->
                                        candidate
                                                .getMetricKey()
                                                .equalsIgnoreCase(state.getConfirmedMetricKey()))
                        .findFirst();
        if (selected.isEmpty()) return prompts.toCandidateLookup(pending, true);
        clear(state);
        save(state);
        return prompts.toResolvedLookup(selected.get());
    }

    /** 记录当前可访问定义的版本快照；与候选查询共用外层事务，确认时再重读校验。 */
    private MetricLookupBo registerCandidates(
            MetricClarificationPo state,
            Integer datasourceId,
            UserContextBo user,
            MetricLookupBo lookup) {
        var available =
                definitions.availableChoices(
                        datasourceId,
                        lookup.candidates().stream().map(MetricInfoBo::getMetricKey).toList(),
                        user);
        var candidates = List.copyOf(available.values());
        state.setDatasourceId(datasourceId);
        state.setCandidatesJson(converter.write(List.copyOf(available.keySet())));
        state.setConfirmedMetricKey("");
        state.setQuestionToolCallId("");
        save(state);
        return candidates.isEmpty() ? noCandidates() : prompts.toCandidateLookup(candidates, true);
    }

    /** Replaces a pending chat question with server-owned options before it reaches the client. */
    @Transactional(isolation = Isolation.REPEATABLE_READ)
    @Override
    public Optional<String> prepareQuestion(ToolCallContext context, String toolCallId) {
        return mapper.find(context.userId(), context.sessionId(), true)
                .filter(state -> !converter.read(state.getCandidatesJson()).isEmpty())
                .filter(state -> state.getConfirmedMetricKey().isEmpty())
                .flatMap(
                        state -> {
                            var user = requireAccess(context, state);
                            List<MetricInfoBo> pending = refreshPending(state, user);
                            if (pending.isEmpty()) return Optional.of(noCandidates().text());
                            state.setQuestionToolCallId(toolCallId);
                            save(state);
                            return Optional.of(prompts.formatChoiceQuestion(pending));
                        });
    }

    /** Only replies to the specific server-owned metric question can acknowledge a chat choice. */
    @Transactional(isolation = Isolation.REPEATABLE_READ)
    @Override
    public Optional<String> acceptUserReply(
            ToolCallContext context, String toolCallId, String reply) {
        return mapper.find(context.userId(), context.sessionId(), true)
                .filter(
                        state ->
                                !state.getQuestionToolCallId().isEmpty()
                                        && state.getQuestionToolCallId().equals(toolCallId))
                .map(
                        state -> {
                            var selected =
                                    selectChoice(converter.read(state.getCandidatesJson()), reply);
                            state.setQuestionToolCallId("");
                            save(state);
                            if (selected.isEmpty()) {
                                return "尚未确认指标，请重新调用 ask_user，要求用户回复候选编号或完整 metricKey。";
                            }
                            return confirm(state, selected.get().metricKey(), context)
                                    ? "用户已明确选择 metricKey="
                                            + selected.get().metricKey()
                                            + "。请使用此 metric_key 重新读取完整口径，获得 RESOLVED 后再继续。"
                                    : "指标候选已变化或不可用，本次选择未确认。请重新查询指标并调用 ask_user。";
                        });
    }

    /** Explicit external-client acknowledgment, deliberately not exposed as an Agent tool. */
    @Transactional(isolation = Isolation.REPEATABLE_READ)
    @Override
    public boolean confirmChoice(ToolCallContext context, String metricKey) {
        var state =
                mapper.find(context.userId(), context.sessionId(), true)
                        .orElseThrow(MetricClarificationServiceImpl::required);
        if (converter.read(state.getCandidatesJson()).stream()
                .noneMatch(
                        candidate -> candidate.metricKey().equalsIgnoreCase(metricKey.strip()))) {
            throw required();
        }
        return confirm(state, metricKey, context);
    }

    @Override
    public void requireResolved(ToolCallContext context) {
        mapper.find(context.userId(), context.sessionId(), false)
                .filter(state -> !converter.read(state.getCandidatesJson()).isEmpty())
                .ifPresent(
                        state -> {
                            throw required();
                        });
    }

    private Optional<MetricChoiceBo> selectChoice(List<MetricChoiceBo> candidates, String reply) {
        String normalized = MetricAliasUtils.normalize(reply);
        // Exact keys take precedence over numeric choices.
        var byKey =
                candidates.stream()
                        .filter(candidate -> candidate.metricKey().equalsIgnoreCase(reply.strip()))
                        .toList();
        if (byKey.size() == 1) return Optional.of(byKey.get(0));
        String choice = normalized.replaceFirst("^(请选择|选择|选)\\s*", "");
        return IntStream.range(0, Math.min(candidates.size(), METRIC_CANDIDATE_DISPLAY_LIMIT))
                .filter(
                        i ->
                                choice.equals(Integer.toString(i + 1))
                                        || choice.equals(Character.toString('a' + i)))
                .mapToObj(candidates::get)
                .findFirst();
    }

    private boolean confirm(
            MetricClarificationPo state, String metricKey, ToolCallContext context) {
        var user = requireAccess(context, state);
        List<MetricChoiceBo> offered = converter.read(state.getCandidatesJson());
        List<MetricInfoBo> pending = refreshPending(state, user);
        // Persist the new version and let the client ask again; throwing would roll it back.
        if (pending.isEmpty() || !offered.equals(converter.read(state.getCandidatesJson())))
            return false;
        state.setConfirmedMetricKey(metricKey.strip());
        state.setQuestionToolCallId("");
        save(state);
        return true;
    }

    private UserContextBo requireAccess(ToolCallContext context, MetricClarificationPo state) {
        var user = permissions.require(context.userId(), PermissionEnum.SEMANTIC_METRIC_READ);
        dataPermissions.requireActiveDatasource(
                user, state.getDatasourceId(), context.datasourceIds());
        return user;
    }

    private List<MetricInfoBo> refreshPending(MetricClarificationPo state, UserContextBo user) {
        List<MetricChoiceBo> stored = converter.read(state.getCandidatesJson());
        var storedKeys =
                stored.stream()
                        .collect(Collectors.toMap(MetricChoiceBo::id, MetricChoiceBo::metricKey));
        var available =
                definitions.availableChoices(
                        state.getDatasourceId(),
                        stored.stream().map(MetricChoiceBo::metricKey).toList(),
                        user);
        available
                .keySet()
                .removeIf(
                        choice ->
                                !choice.metricKey().equalsIgnoreCase(storedKeys.get(choice.id())));
        var choices = List.copyOf(available.keySet());
        if (!choices.equals(stored)) {
            state.setCandidatesJson(converter.write(choices));
            state.setConfirmedMetricKey("");
            state.setQuestionToolCallId("");
            save(state);
        }
        return List.copyOf(available.values());
    }

    private MetricLookupBo noCandidates() {
        return new MetricLookupBo(
                MetricLookupBo.Status.NOT_FOUND,
                "匹配的指标均已不可用，澄清状态已清空。请补充其他指标名称或 metric_key 重新查询。",
                List.of(),
                false);
    }

    private void clear(MetricClarificationPo state) {
        state.setCandidatesJson("[]");
        state.setConfirmedMetricKey("");
        state.setQuestionToolCallId("");
    }

    private MetricClarificationPo lockState(ToolCallContext context) {
        if (context.userId() == null
                || context.sessionId() == null
                || context.sessionId().isBlank()
                || context.sessionId().length() > 255) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("指标查询需要有效的用户和会话")
                    .toException();
        }
        MetricClarificationPo initial = new MetricClarificationPo();
        initial.setUserId(context.userId());
        initial.setSessionId(context.sessionId());
        // 0 表示尚未选择数据源；空候选和确认状态与主动清空时采用相同业务规则。
        initial.setDatasourceId(0);
        clear(initial);
        initial.setCreatorId(context.userId().longValue());
        initial.setUpdaterId(context.userId().longValue());
        // 先 UPSERT 再锁读，避免会话首次创建状态时发生间隙锁升级。
        mapper.insertIfAbsent(initial);
        return mapper.find(context.userId(), context.sessionId(), true)
                .orElseThrow(
                        () ->
                                BusinessErrorBuilder.forType(ErrorType.DATA_CONFLICT)
                                        .message("指标选择状态初始化失败，请重试")
                                        .toException());
    }

    private void save(MetricClarificationPo state) {
        if (mapper.updateById(state) != 1) {
            throw BusinessErrorBuilder.forType(ErrorType.DATA_CONFLICT)
                    .message("指标选择状态发生变化，请重试")
                    .toException();
        }
    }

    private static BusinessException required() {
        return BusinessErrorBuilder.forType(ErrorType.METRIC_CLARIFICATION_REQUIRED)
                .message("请先确认当前会话的指标口径，再用 metric_key 读取完整定义；确认前不能执行数据操作")
                .toException();
    }
}
