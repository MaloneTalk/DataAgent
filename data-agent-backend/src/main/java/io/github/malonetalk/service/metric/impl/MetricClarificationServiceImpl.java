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

import static io.github.malonetalk.helper.metric.MetricClarificationHelper.clear;
import static io.github.malonetalk.helper.metric.MetricClarificationHelper.resetChoice;
import static io.github.malonetalk.helper.metric.MetricClarificationHelper.selectChoice;
import static io.github.malonetalk.helper.metric.MetricClarificationHelper.versionKey;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.mapper.MetricClarificationMapper;
import io.github.malonetalk.model.bo.AnswerProvenanceBo.MetricUse;
import io.github.malonetalk.model.bo.MetricChoiceBo;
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
import io.github.malonetalk.utils.LogValueUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** A model-generated key cannot acknowledge a choice; only a client/user reply can. */
@Service
@Slf4j
@RequiredArgsConstructor
public class MetricClarificationServiceImpl implements MetricClarificationService {
    private final PlatformTransactionManager transactionManager;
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
                        .set(MetricClarificationPo::getDatasourceId, 0)
                        .set(MetricClarificationPo::getCandidatesJson, "[]")
                        .set(MetricClarificationPo::getResolvedMetricsJson, "{}")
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
        var datasourceId = datasource.getId();
        if (metricKey.filter(value -> !value.isBlank()).isEmpty()
                && hint.filter(value -> !value.isBlank()).isEmpty()) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("metric_key 和 hint 至少填写一项")
                    .toException();
        }
        MetricClarificationPo state = lockState(context);
        boolean pending = hasCandidates(state);
        var lookup =
                pending
                        ? resolvePending(state, datasourceId, context, metricKey)
                        : metrics.lookupCaliber(datasourceId, metricKey, hint, user);
        if (lookup.status() == MetricLookupBo.Status.RESOLVED) {
            var versions = converter.readVersions(state.getResolvedMetricsJson());
            var evidence = new ArrayList<MetricUse>();
            boolean changed = pending;
            // 同一问题中的独立指标在会话行锁下统一确认。仅聊天证据需要保留版本。
            for (var resolution : lookup.resolutions()) {
                var version = converter.toChoice(resolution);
                var old = versions.put(versionKey(datasourceId, version), version);
                if (!version.equals(old)) changed = true;
                if (context.execution().isPresent())
                    evidence.add(metricConverter.toResolvedUse(resolution.root(), version));
            }
            if (changed) {
                converter.setVersions(state, versions);
                save(state);
            }
            // 指标可读不授予浏览其他字段的权限，维度提示沿用表结构读取权限。
            boolean includeDimensions = permissions.has(user, PermissionEnum.DATA_SCHEMA_READ);
            return prompts.toToolResult(lookup, datasourceId, hint, includeDimensions, evidence);
        }
        if (!pending && lookup.requiresClarification()) {
            var candidates = converter.toPending(lookup);
            // 新歧义使同组候选的旧确认失效，不能凭先前读取过的另一个 key 跳过本次选择。
            var versions = converter.readVersions(state.getResolvedMetricsJson());
            candidates.groups().stream()
                    .flatMap(List::stream)
                    .forEach(c -> versions.remove(versionKey(datasourceId, c)));
            converter.setVersions(state, versions);
            state.setDatasourceId(datasourceId);
            converter.setCandidates(state, candidates);
            resetChoice(state);
            save(state);
        }
        return prompts.toToolResult(lookup, datasourceId, hint, false, List.of());
    }

    /** 候选已存在时只接受用户确认的 key，模型自身给出的 key 不能解除澄清阻塞。 */
    private MetricLookupBo resolvePending(
            MetricClarificationPo state,
            Integer datasourceId,
            ToolCallContext context,
            Optional<String> metricKey) {
        var lookup = refreshPending(state, context).lookup();
        if (!lookup.requiresClarification()) return lookup;
        if (!datasourceId.equals(state.getDatasourceId())) throw required();
        String confirmed = state.getConfirmedMetricKey();
        if (confirmed.isEmpty()
                || metricKey.filter(key -> key.strip().equalsIgnoreCase(confirmed)).isEmpty())
            return lookup;
        var selected =
                lookup.currentCandidates().stream()
                        .filter(r -> r.root().getMetricKey().equalsIgnoreCase(confirmed))
                        .findFirst();
        if (selected.isEmpty()) return lookup;
        var resolved = new ArrayList<>(lookup.resolutions());
        if (resolved.stream().noneMatch(r -> r.root().getMetricKey().equalsIgnoreCase(confirmed)))
            resolved.add(selected.get());
        // 每次重读仅消费当前组的用户确认。后续组必须重新提问，不能沿用同一个 key 或回复。
        var groups = lookup.conflicts();
        if (groups.size() > 1) {
            var next = MetricLookupBo.ambiguous(resolved, groups.subList(1, groups.size()));
            converter.setCandidates(state, converter.toPending(next));
            resetChoice(state);
            save(state);
            return next;
        }
        clear(state);
        return MetricLookupBo.resolved(resolved);
    }

    /** Replaces a pending chat question with server-owned options before it reaches the client. */
    @Transactional(isolation = Isolation.REPEATABLE_READ)
    @Override
    public Optional<String> prepareQuestion(ToolCallContext context, String toolCallId) {
        return mapper.find(context.userId(), context.sessionId(), true)
                .filter(this::hasCandidates)
                .flatMap(
                        state -> {
                            var pending =
                                    refreshPending(state, context).lookup().currentCandidates();
                            if (pending.isEmpty())
                                return Optional.of("匹配的指标均已不可用，请补充其他名称或 key 重新检索。");
                            if (!state.getConfirmedMetricKey().isEmpty()) return Optional.empty();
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
                                    selectChoice(
                                            converter.read(state.getCandidatesJson()).current(),
                                            reply);
                            if (selected.isEmpty()) {
                                state.setQuestionToolCallId("");
                                save(state);
                                return "尚未确认指标，请重新调用 ask_user，要求用户回复候选编号或完整 metricKey。";
                            }
                            return confirm(state, selected.get().metricKey(), context)
                                    ? "用户已明确选择 metricKey="
                                            + selected.get().metricKey()
                                            + "。请用此 metric_key 重读。若仍为 AMBIGUOUS，用 ask_user 询问当前组，取得"
                                            + " RESOLVED 后再继续。"
                                    : "指标候选已变化或不可用，本次选择未确认。请重新查询指标并调用 ask_user。";
                        });
    }

    /** 显式用户选择确认，通过外部 CLI 工具暴露，不注册到内置聊天 Agent。 */
    @Transactional(isolation = Isolation.REPEATABLE_READ)
    @Override
    public boolean confirmChoice(ToolCallContext context, String metricKey) {
        var state =
                mapper.find(context.userId(), context.sessionId(), true)
                        .orElseThrow(MetricClarificationServiceImpl::required);
        return confirm(state, metricKey, context);
    }

    @Override
    public void requireResolved(ToolCallContext context) {
        resolvedState(context);
    }

    private boolean hasCandidates(MetricClarificationPo state) {
        return !converter.read(state.getCandidatesJson()).groups().isEmpty();
    }

    private Optional<MetricClarificationPo> resolvedState(ToolCallContext context) {
        // 常规查询只读一次。只有遇到待选项才开启短事务，锁定并重新读取最新状态。
        var current = mapper.find(context.userId(), context.sessionId(), false);
        if (current.filter(this::hasCandidates).isEmpty()) return current;

        // 候选刷新必须在拒绝执行或拒绝旧版本前提交，避免业务异常回滚已完成的失效清理。
        var recovery = new TransactionTemplate(transactionManager);
        recovery.setIsolationLevel(Isolation.REPEATABLE_READ.value());
        var refreshed =
                recovery.execute(
                        status -> {
                            var locked = mapper.find(context.userId(), context.sessionId(), true);
                            locked.filter(this::hasCandidates)
                                    .ifPresent(state -> refreshPending(state, context));
                            return locked;
                        });
        if (refreshed == null || refreshed.filter(this::hasCandidates).isPresent())
            throw required();
        return refreshed;
    }

    @Override
    public void requireConfirmed(
            ToolCallContext context, Integer datasourceId, List<MetricChoiceBo> versions) {
        var known =
                resolvedState(context)
                        .map(s -> converter.readVersions(s.getResolvedMetricsJson()))
                        .orElseGet(Map::of);
        for (var version : versions) {
            if (!version.equals(known.get(versionKey(datasourceId, version)))) {
                throw BusinessErrorBuilder.forType(ErrorType.METRIC_RESOLUTION_STALE)
                        .message("当前会话未读取该指标或口径已变化：" + version.metricKey())
                        .hint("请在同一会话和数据源用 get_metric_caliber 重新读取该 metric_key，取得 RESOLVED 后再查询。")
                        .toException();
            }
        }
    }

    private boolean confirm(
            MetricClarificationPo state, String metricKey, ToolCallContext context) {
        // 先重验权限及版本，再检查用户选择，避免向已撤权的调用者透露原候选是否存在。
        var pending = refreshPending(state, context);
        // 失效和刷新必须正常返回，让事务提交。用户须重新确认更新后的候选。
        if (pending.changed()) return false;
        if (pending.lookup().currentCandidates().stream()
                .noneMatch(r -> r.root().getMetricKey().equalsIgnoreCase(metricKey.strip())))
            throw required();
        state.setConfirmedMetricKey(metricKey.strip());
        state.setQuestionToolCallId("");
        save(state);
        return true;
    }

    private record Pending(MetricLookupBo lookup, boolean changed) {}

    /** 只有实际撤权或停用才撤销阻塞。切换本轮数据源不能代替用户确认。 */
    private Pending refreshPending(MetricClarificationPo state, ToolCallContext context) {
        var stored = converter.read(state.getCandidatesJson());
        if (stored.groups().isEmpty()) throw required();
        var user = permissions.user(context.userId());
        int source = state.getDatasourceId();
        if (!permissions.has(user, PermissionEnum.SEMANTIC_METRIC_READ)
                || !dataPermissions.accessibleDatasourceIds(user).contains(source)) {
            clear(state);
            save(state);
            log.warn(
                    "Metric choice unavailable: userId={}, sessionId={}, datasourceId={}",
                    LogValueUtils.identifier(context.userId()),
                    LogValueUtils.identifier(context.sessionId()),
                    LogValueUtils.identifier(source));
            return new Pending(MetricLookupBo.notFound(List.of()), true);
        }
        var storedKeys =
                stored.all()
                        .distinct()
                        .collect(Collectors.toMap(MetricChoiceBo::id, MetricChoiceBo::metricKey));
        var available =
                definitions
                        .readableDefinitions(
                                state.getDatasourceId(),
                                List.copyOf(storedKeys.values()),
                                dataPermissions.loadScope(user, state.getDatasourceId()))
                        .stream()
                        .filter(
                                r ->
                                        r.root()
                                                .getMetricKey()
                                                .equalsIgnoreCase(storedKeys.get(r.root().getId())))
                        .toList();
        // 即使本轮未选原数据源，也可核实候选是否已全部失效。仍有效则继续阻塞且不返回详情。
        if (!available.isEmpty() && !context.datasourceIds().contains(source)) throw required();
        var lookup = converter.restore(stored, available);
        var choices = converter.toPending(lookup);
        boolean changed = !choices.equals(stored);
        if (changed) {
            if (choices.groups().isEmpty()) clear(state);
            else {
                converter.setCandidates(state, choices);
                resetChoice(state);
            }
            save(state);
        }
        return new Pending(lookup, changed);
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
                .message("请先确认当前会话的指标口径，再用 metric_key 取得 RESOLVED；确认前不能执行数据操作")
                .toException();
    }
}
