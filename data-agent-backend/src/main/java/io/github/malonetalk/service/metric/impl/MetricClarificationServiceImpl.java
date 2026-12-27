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

import static io.github.malonetalk.helper.metric.MetricClarificationHelper.advance;
import static io.github.malonetalk.helper.metric.MetricClarificationHelper.clear;
import static io.github.malonetalk.helper.metric.MetricClarificationHelper.forgetConflicts;
import static io.github.malonetalk.helper.metric.MetricClarificationHelper.hasPending;
import static io.github.malonetalk.helper.metric.MetricClarificationHelper.mergeVersions;
import static io.github.malonetalk.helper.metric.MetricClarificationHelper.requireLookupInput;
import static io.github.malonetalk.helper.metric.MetricClarificationHelper.requireVersions;
import static io.github.malonetalk.helper.metric.MetricClarificationHelper.required;
import static io.github.malonetalk.helper.metric.MetricClarificationHelper.selectChoice;
import static io.github.malonetalk.utils.LogValueUtils.identifier;

import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.model.bo.MetricChoiceBo;
import io.github.malonetalk.model.bo.MetricChoiceBo.Pending;
import io.github.malonetalk.model.bo.MetricChoiceBo.Prompt;
import io.github.malonetalk.model.bo.MetricChoiceBo.Snapshot;
import io.github.malonetalk.model.bo.MetricLookupBo;
import io.github.malonetalk.model.bo.MetricResolutionBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.ToolResultBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.converter.MetricChoiceConverter;
import io.github.malonetalk.model.converter.MetricConverter;
import io.github.malonetalk.model.converter.MetricPromptConverter;
import io.github.malonetalk.model.po.MetricClarificationPo;
import io.github.malonetalk.service.metric.MetricClarificationService;
import io.github.malonetalk.service.metric.MetricDefinitionService;
import io.github.malonetalk.service.metric.MetricQueryService;
import io.github.malonetalk.service.metric.impl.MetricClarificationStore.Access;
import io.github.malonetalk.service.permission.DataPermissionService;
import io.github.malonetalk.utils.TransactionUtils;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** A model-generated key cannot acknowledge a choice; only a client/user reply can. */
@Service
@Slf4j
@RequiredArgsConstructor
public class MetricClarificationServiceImpl implements MetricClarificationService {
    private final MetricClarificationStore store;
    private final MetricQueryService metrics;
    private final MetricDefinitionService definitions;
    private final MetricChoiceConverter converter;
    private final MetricConverter metricConverter;
    private final MetricPromptConverter prompts;
    private final DataPermissionService dataPermissions;

    @Transactional
    @Override
    public void clearSession(String sessionId) {
        store.clearSession(sessionId);
    }

    @Transactional(isolation = Isolation.REPEATABLE_READ)
    @Override
    public ToolResultBo lookup(
            ToolCallContext context,
            Integer datasourceId,
            Optional<String> metricKey,
            Optional<String> hint) {
        requireLookupInput(context, metricKey, hint);
        var state = store.lockState(context);
        var granted = store.access(state, context);
        if (granted.isEmpty()) return prompts.invalidated(datasourceId);
        var access = granted.get();
        var key = metricKey.map(String::strip).filter(k -> !k.isEmpty());
        if (!hasPending(state)) {
            dataPermissions.requireActiveDatasource(
                    access.user(), datasourceId, context.datasourceIds());
            return search(state, context, datasourceId, access, key, hint);
        }
        if (!datasourceId.equals(state.getDatasourceId())) throw required();
        var pending = store.loadPending(state);
        if (pending.cancelRequired())
            return prompts.cancelRequired(datasourceId, externalChoiceId(context, pending));

        boolean original =
                hint.map(converter::hintHash).filter(pending.hintHash()::equals).isPresent();
        try {
            if (!pending.groups().isEmpty())
                return resume(state, context, access, pending, key, hint, original);
            // 已失效的确认不能通过换 key 或改写问题解除。
            if (!original || key.isPresent()) return prompts.invalidated(datasourceId);
            return search(state, context, datasourceId, access, key, hint);
        } catch (BusinessException e) {
            // 仅原问题重查超限时允许用户放弃本轮。首次检索照常返回具体错误码。
            if (e.getErrorCode() != ErrorCode.METRIC_SEARCH_LIMIT_EXCEEDED
                    && e.getErrorCode() != ErrorCode.METRIC_CANDIDATE_LIMIT_EXCEEDED) throw e;
            return invalidate(state, context, Pending.cancelRequest(), e.getErrorCode().name());
        }
    }

    private ToolResultBo search(
            MetricClarificationPo state,
            ToolCallContext context,
            Integer datasourceId,
            Access access,
            Optional<String> metricKey,
            Optional<String> hint) {
        var lookup =
                metrics.lookupCaliber(
                        datasourceId, metricKey, hint, access.user(), access.dimensions());
        if (lookup.status() == MetricLookupBo.Status.NOT_FOUND) {
            // 原问题已重新检索且没有可读命中，不再保留失效的阻塞。
            if (hasPending(state)) store.discard(state);
            return prompts.notFound(datasourceId, lookup);
        }
        if (!lookup.requiresClarification()) {
            var selected = lookup.resolutions().stream().map(converter::toChoice).toList();
            return resolved(
                    state, context, access.dimensions(), lookup.resolutions(), selected, hint);
        }
        var choices = converter.snapshot(lookup, hint.orElseThrow()).pending();
        var versions = converter.readVersions(state.getResolvedMetricsJson());
        forgetConflicts(versions, datasourceId, choices);
        converter.setVersions(state, versions);
        state.setDatasourceId(datasourceId);
        store.savePending(state, choices);
        return prompts.ambiguous(
                datasourceId, lookup.conflicts().get(0), externalChoiceId(context, choices));
    }

    /** 确认后仍需在原数据源重读同一 key。最后一组与所有已读版本在同一事务提交。 */
    private ToolResultBo resume(
            MetricClarificationPo state,
            ToolCallContext context,
            Access access,
            Pending pending,
            Optional<String> metricKey,
            Optional<String> hint,
            boolean original) {
        var source = state.getDatasourceId();
        var confirmed = state.getConfirmedMetricKey();
        boolean reread =
                !confirmed.isEmpty()
                        && metricKey.filter(confirmed::equalsIgnoreCase).isPresent()
                        && (original || pending.hintHash().isEmpty());
        Map<MetricChoiceBo, MetricResolutionBo> available;
        if (reread && original) {
            // 新增表列授权不改变检索索引版本。必须按当前权限重跑原问题，复核已消费组及独立命中。
            var lookup =
                    metrics.lookupCaliber(
                            source,
                            Optional.empty(),
                            hint,
                            access.user(),
                            access.dimensions() && pending.groups().size() == 1);
            if (!lookup.requiresClarification()
                    || lookup.searchVersion() != pending.searchVersion())
                return invalidate(state, context, Pending.restart(pending.hintHash()), "search");
            var snapshot = converter.snapshot(lookup, hint.orElseThrow());
            if (!snapshot.pending().matchHash().equals(pending.matchHash())
                    || !pending.all().allMatch(snapshot.available()::containsKey))
                return invalidate(state, context, Pending.restart(pending.hintHash()), "matches");
            available = snapshot.available();
        } else {
            // 旧会话没有原问题摘要，仅允许重新确认并重读它原有的候选。
            available = verify(state, pending, access.user(), reread && access.dimensions());
            if (available.isEmpty())
                return invalidate(
                        state, context, Pending.restart(pending.hintHash()), "candidates");
        }
        if (!confirmed.isEmpty()) {
            if (!reread) return prompts.rereadRequired(source, confirmed);
            pending = advance(pending, confirmed);
            if (pending.groups().isEmpty()) {
                var resolved = pending.selected().stream().map(available::get).toList();
                return resolved(
                        state, context, access.dimensions(), resolved, pending.selected(), hint);
            }
            store.savePending(state, pending);
        }
        return prompts.ambiguous(
                source,
                converter.currentGroup(pending, available),
                externalChoiceId(context, pending));
    }

    private ToolResultBo invalidate(
            MetricClarificationPo state,
            ToolCallContext context,
            Pending replacement,
            String reason) {
        store.invalidate(state, replacement, reason);
        var source = state.getDatasourceId();
        return replacement.cancelRequired()
                ? prompts.cancelRequired(source, externalChoiceId(context, replacement))
                : prompts.invalidated(source);
    }

    private Optional<String> externalChoiceId(ToolCallContext context, Pending pending) {
        return context.execution().isEmpty() ? Optional.of(pending.choiceId()) : Optional.empty();
    }

    /** 所有组完成后才在行锁内一次写入已读版本，聊天证据使用同一批授权定义。 */
    private ToolResultBo resolved(
            MetricClarificationPo state,
            ToolCallContext context,
            boolean dimensions,
            List<MetricResolutionBo> resolved,
            List<MetricChoiceBo> selected,
            Optional<String> hint) {
        var datasourceId = resolved.get(0).root().getDatasourceId();
        var versions = converter.readVersions(state.getResolvedMetricsJson());
        boolean changed = mergeVersions(versions, datasourceId, selected);
        if (changed || hasPending(state)) {
            clear(state);
            converter.setVersions(state, versions);
            store.save(state);
        }
        // 指标可读不授予浏览其他字段的权限，维度提示沿用表结构读取权限。
        return prompts.resolved(
                datasourceId,
                resolved,
                hint,
                dimensions,
                context.execution().isPresent()
                        ? metricConverter.toResolvedUses(resolved, selected)
                        : List.of());
    }

    /** 提问内容由服务端当前可读候选或取消请求生成，不能由模型替换。 */
    @Transactional(isolation = Isolation.REPEATABLE_READ)
    @Override
    public Optional<Prompt> prepareQuestion(ToolCallContext context, String toolCallId) {
        var locked = store.lockPending(context);
        if (locked.isEmpty()) return Optional.empty();
        var state = locked.get();
        var current = currentChoice(state, context);
        if (current.isEmpty()) return Optional.of(Prompt.retry(MetricPromptConverter.RESTART));
        var snapshot = current.get();
        String question;
        if (snapshot.pending().cancelRequired()) question = MetricPromptConverter.CANCEL_QUESTION;
        else if (snapshot.available().isEmpty())
            return Optional.of(Prompt.retry(MetricPromptConverter.RESTART));
        else if (!state.getConfirmedMetricKey().isEmpty())
            return Optional.of(
                    Prompt.retry(prompts.rereadInstruction(state.getConfirmedMetricKey())));
        else
            question =
                    prompts.formatChoiceQuestion(
                            converter.currentGroup(snapshot.pending(), snapshot.available()));
        state.setQuestionToolCallId(toolCallId);
        store.save(state);
        return Optional.of(Prompt.ask(question));
    }

    /** 只有对本次绑定提问的真实回复才允许确认或放弃本轮。 */
    @Transactional(isolation = Isolation.REPEATABLE_READ)
    @Override
    public Optional<String> acceptUserReply(
            ToolCallContext context, String toolCallId, String reply) {
        var locked = store.lockPending(context);
        if (locked.isEmpty()) return Optional.empty();
        var state = locked.get();
        String question = state.getQuestionToolCallId();
        if (question.isEmpty() || !question.equals(toolCallId)) return Optional.empty();
        var current = currentChoice(state, context);
        if (current.isEmpty()) return Optional.of(MetricPromptConverter.RESTART);
        var pending = current.get().pending();
        // 复核可能重绑或作废旧问题，不能将之前的编号或同意用于新一轮。
        if (!question.equals(state.getQuestionToolCallId()))
            return Optional.of(
                    pending.hintHash().isEmpty()
                            ? "本次提问已失效，请重新调用 ask_user。"
                            : MetricPromptConverter.RESTART);
        if (pending.cancelRequired()) {
            if (!"取消本轮".equals(reply.strip())) {
                state.setQuestionToolCallId("");
                store.save(state);
                return Optional.of("尚未取消，请重新调用 ask_user 征求用户同意。");
            }
            var source = state.getDatasourceId();
            store.discard(state);
            TransactionUtils.afterCommit(
                    () ->
                            log.info(
                                    "Metric clarification cancelled: userId={}, sessionId={},"
                                            + " datasourceId={}",
                                    identifier(context.userId()),
                                    identifier(context.sessionId()),
                                    identifier(source)));
            return Optional.of("本轮指标澄清已取消，请缩小范围重新检索。");
        }
        var selected = selectChoice(pending.current(), reply);
        if (selected.isEmpty()) {
            state.setQuestionToolCallId("");
            store.save(state);
            return Optional.of("尚未确认指标，请重新调用 ask_user，要求用户回复候选编号或完整 metricKey，数字 key 请写成 key=数字。");
        }
        var key = selected.get().metricKey();
        store.confirm(state, key);
        // 外部确认由工具出口记录，聊天回复在确认事务实际提交后记录。
        TransactionUtils.afterCommit(
                () ->
                        log.info(
                                "Metric choice confirmed: userId={}, sessionId={}, metricId={}",
                                identifier(context.userId()),
                                identifier(context.sessionId()),
                                identifier(selected.get().id())));
        return Optional.of(prompts.rereadInstruction(key));
    }

    /** 迟到的重试不能确认下一组或取消新的提问，即使两个组共享相同 key。 */
    @Transactional(isolation = Isolation.REPEATABLE_READ)
    @Override
    public boolean confirmChoice(
            ToolCallContext context, String choiceId, Optional<String> metricKey) {
        var locked = store.lockPending(context);
        if (locked.isEmpty()) return false;
        var state = locked.get();
        var current = currentChoice(state, context);
        if (current.isEmpty()) return false;
        var pending = current.get().pending();
        if (pending.choiceId().isEmpty() || !pending.choiceId().equals(choiceId)) return false;
        if (metricKey.isEmpty()) {
            if (!pending.cancelRequired()) return false;
            store.discard(state);
            return true;
        }
        if (pending.cancelRequired()) return false;
        String key = metricKey.orElseThrow().strip();
        if (!state.getConfirmedMetricKey().isEmpty())
            return state.getConfirmedMetricKey().equalsIgnoreCase(key);
        if (pending.current().stream().noneMatch(c -> c.metricKey().equalsIgnoreCase(key)))
            throw required();
        store.confirm(state, key);
        return true;
    }

    @Override
    public void requireResolved(ToolCallContext context) {
        store.resolvedState(context);
    }

    @Override
    public void requireConfirmed(
            ToolCallContext context, Integer datasourceId, List<MetricChoiceBo> versions) {
        var known =
                store.resolvedState(context)
                        .map(s -> converter.readVersions(s.getResolvedMetricsJson()))
                        .orElseGet(Map::of);
        requireVersions(known, datasourceId, versions);
    }

    /** 聊天提问、回复和外部确认共用一次权限与候选复核。失效后返回新状态，旧回复不能匹配。 */
    private Optional<Snapshot> currentChoice(MetricClarificationPo state, ToolCallContext context) {
        var access = store.access(state, context);
        if (access.isEmpty()) return Optional.empty();
        var pending = store.loadPending(state);
        var available = verify(state, pending, access.get().user(), false);
        if (!pending.groups().isEmpty() && available.isEmpty()) {
            pending = Pending.restart(pending.hintHash());
            store.invalidate(state, pending, "candidates");
        }
        return Optional.of(new Snapshot(pending, available));
    }

    /** 展示和确认只复核已知候选。按完整的 ID、key 和依赖闭包版本拒绝同名重建或编号漂移。 */
    private Map<MetricChoiceBo, MetricResolutionBo> verify(
            MetricClarificationPo state, Pending pending, UserContextBo user, boolean dimensions) {
        var source = state.getDatasourceId();
        if (pending.groups().isEmpty()
                || metrics.searchVersion(source)
                        .filter(v -> v == pending.searchVersion())
                        .isEmpty()) return Map.of();
        var scope = dataPermissions.loadScope(user, source);
        var keys = pending.all().map(MetricChoiceBo::metricKey).distinct().toList();
        var available =
                converter.byChoice(
                        definitions.readableDefinitions(source, keys, scope, dimensions));
        return pending.all().allMatch(available::containsKey) ? available : Map.of();
    }
}
