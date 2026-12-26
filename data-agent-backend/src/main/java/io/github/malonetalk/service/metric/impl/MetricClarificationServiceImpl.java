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
import static io.github.malonetalk.helper.metric.MetricClarificationHelper.mergeVersions;
import static io.github.malonetalk.helper.metric.MetricClarificationHelper.requireLookupInput;
import static io.github.malonetalk.helper.metric.MetricClarificationHelper.requireVersions;
import static io.github.malonetalk.helper.metric.MetricClarificationHelper.resetChoice;
import static io.github.malonetalk.helper.metric.MetricClarificationHelper.selectChoice;
import static io.github.malonetalk.utils.LogValueUtils.identifier;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.mapper.MetricClarificationMapper;
import io.github.malonetalk.model.bo.MetricChoiceBo;
import io.github.malonetalk.model.bo.MetricChoiceBo.Pending;
import io.github.malonetalk.model.bo.MetricChoiceBo.Prompt;
import io.github.malonetalk.model.bo.MetricLookupBo;
import io.github.malonetalk.model.bo.MetricResolutionBo;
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
import io.github.malonetalk.utils.TransactionUtils;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** A model-generated key cannot acknowledge a choice; only a client/user reply can. */
@Service
@Slf4j
@RequiredArgsConstructor
public class MetricClarificationServiceImpl implements MetricClarificationService {
    private final TransactionTemplate transactions;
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
        requireLookupInput(context, metricKey, hint);
        var state = lockState(context);
        if (hasPending(state)) {
            var pending = converter.read(state.getCandidatesJson());
            var available = verify(state, pending, context);
            if (!hasPending(state)) return prompts.invalidated(datasourceId);
            if (!datasourceId.equals(state.getDatasourceId())) throw required();
            if (!available.isEmpty())
                return resume(state, context, user, pending, available, metricKey, hint);

            // 失效后的精确 key 或其他问题不能代替原问题重查；旧记录缺少摘要时仍要求传 hint。
            if (metricKey.filter(key -> !key.isBlank()).isPresent())
                return prompts.invalidated(datasourceId);
            String original = pending.hintHash();
            if (!original.isEmpty() && !original.equals(converter.hintHash(hint.orElseThrow())))
                return prompts.invalidated(datasourceId);
        }

        var lookup = metrics.lookupCaliber(datasourceId, metricKey, hint, user);
        if (lookup.status() == MetricLookupBo.Status.NOT_FOUND) {
            // 原问题已重新检索且没有可读命中，不再保留失效的阻塞。
            if (hasPending(state)) {
                clear(state);
                save(state);
            }
            return prompts.notFound(datasourceId, lookup);
        }
        if (!lookup.requiresClarification()) {
            var selected = lookup.resolutions().stream().map(converter::toChoice).toList();
            return resolved(state, context, user, lookup.resolutions(), selected, hint);
        }
        var choices = converter.toPending(lookup, hint.orElseThrow());
        var versions = converter.readVersions(state.getResolvedMetricsJson());
        forgetConflicts(versions, datasourceId, choices);
        converter.setVersions(state, versions);
        state.setDatasourceId(datasourceId);
        savePending(state, choices);
        return prompts.ambiguous(
                datasourceId, lookup.conflicts().get(0), externalChoiceId(context, choices));
    }

    /** 确认后仍需重读同一 key。最后一组与所有已读版本在同一事务提交。 */
    private ToolResultBo resume(
            MetricClarificationPo state,
            ToolCallContext context,
            UserContextBo user,
            Pending pending,
            Map<MetricChoiceBo, MetricResolutionBo> available,
            Optional<String> metricKey,
            Optional<String> hint) {
        var datasourceId = state.getDatasourceId();
        var confirmed = state.getConfirmedMetricKey();
        if (!confirmed.isEmpty()) {
            if (metricKey.filter(key -> key.strip().equalsIgnoreCase(confirmed)).isEmpty())
                return prompts.rereadRequired(datasourceId, confirmed);
            pending = advance(pending, confirmed);
            if (pending.groups().isEmpty()) {
                var resolved = pending.selected().stream().map(available::get).toList();
                return resolved(state, context, user, resolved, pending.selected(), hint);
            }
            savePending(state, pending);
        }
        return prompts.ambiguous(
                datasourceId,
                converter.currentGroup(pending, available),
                externalChoiceId(context, pending));
    }

    private Optional<String> externalChoiceId(ToolCallContext context, Pending pending) {
        return context.execution().isEmpty() ? Optional.of(pending.choiceId()) : Optional.empty();
    }

    /** 所有组完成后才在行锁内一次写入已读版本，聊天证据使用同一批授权定义。 */
    private ToolResultBo resolved(
            MetricClarificationPo state,
            ToolCallContext context,
            UserContextBo user,
            List<MetricResolutionBo> resolved,
            List<MetricChoiceBo> selected,
            Optional<String> hint) {
        var datasourceId = resolved.get(0).root().getDatasourceId();
        var versions = converter.readVersions(state.getResolvedMetricsJson());
        boolean changed = mergeVersions(versions, datasourceId, selected);
        if (changed || hasPending(state)) {
            clear(state);
            converter.setVersions(state, versions);
            save(state);
        }
        // 指标可读不授予浏览其他字段的权限，维度提示沿用表结构读取权限。
        return prompts.resolved(
                datasourceId,
                resolved,
                hint,
                permissions.has(user, PermissionEnum.DATA_SCHEMA_READ),
                context.execution().isPresent()
                        ? metricConverter.toResolvedUses(resolved, selected)
                        : List.of());
    }

    private void savePending(MetricClarificationPo state, Pending pending) {
        converter.setCandidates(state, pending);
        resetChoice(state);
        save(state);
    }

    /** Replaces a pending chat question with server-owned options before it reaches the client. */
    @Transactional(isolation = Isolation.REPEATABLE_READ)
    @Override
    public Optional<Prompt> prepareQuestion(ToolCallContext context, String toolCallId) {
        var locked = lockPending(context);
        if (locked.isEmpty()) return Optional.empty();
        var state = locked.get();
        var pending = converter.read(state.getCandidatesJson());
        var available = verify(state, pending, context);
        if (available.isEmpty()) return Optional.of(Prompt.retry(MetricPromptConverter.RESTART));
        if (!state.getConfirmedMetricKey().isEmpty())
            return Optional.of(
                    Prompt.retry(prompts.rereadInstruction(state.getConfirmedMetricKey())));
        state.setQuestionToolCallId(toolCallId);
        save(state);
        var current = converter.currentGroup(pending, available);
        return Optional.of(Prompt.ask(prompts.formatChoiceQuestion(current)));
    }

    /** Only replies to the specific server-owned metric question can acknowledge a chat choice. */
    @Transactional(isolation = Isolation.REPEATABLE_READ)
    @Override
    public Optional<String> acceptUserReply(
            ToolCallContext context, String toolCallId, String reply) {
        var locked = lockPending(context);
        if (locked.isEmpty()) return Optional.empty();
        var state = locked.get();
        String question = state.getQuestionToolCallId();
        if (question.isEmpty() || !question.equals(toolCallId)) return Optional.empty();

        // 先复核原问题，候选变更后不能用旧编号选择新候选。
        var pending = converter.read(state.getCandidatesJson());
        if (verify(state, pending, context).isEmpty())
            return Optional.of(MetricPromptConverter.RESTART);
        var selected = selectChoice(pending.current(), reply);
        if (selected.isEmpty()) {
            state.setQuestionToolCallId("");
            save(state);
            return Optional.of("尚未确认指标，请重新调用 ask_user，要求用户回复候选编号或完整 metricKey，数字 key 请写成 key=数字。");
        }
        var key = selected.get().metricKey();
        confirm(state, key);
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

    /** 显式用户选择确认，通过外部 CLI 工具暴露，不注册到内置聊天 Agent。 */
    @Transactional(isolation = Isolation.REPEATABLE_READ)
    @Override
    public boolean confirmChoice(ToolCallContext context, String choiceId, String metricKey) {
        var locked = lockPending(context);
        if (locked.isEmpty()) return false;
        var state = locked.get();
        var pending = converter.read(state.getCandidatesJson());
        // 迟到的重试不能确认下一组，即使两个组共享相同 key。正常返回以提交失效清理。
        if (verify(state, pending, context).isEmpty() || !pending.choiceId().equals(choiceId))
            return false;
        if (!state.getConfirmedMetricKey().isEmpty())
            return state.getConfirmedMetricKey().equalsIgnoreCase(metricKey.strip());
        String key = metricKey.strip();
        if (pending.current().stream().noneMatch(c -> c.metricKey().equalsIgnoreCase(key)))
            throw required();
        confirm(state, key);
        return true;
    }

    @Override
    public void requireResolved(ToolCallContext context) {
        resolvedState(context);
    }

    private Optional<MetricClarificationPo> lockPending(ToolCallContext context) {
        return mapper.find(context.userId(), context.sessionId(), true).filter(this::hasPending);
    }

    private boolean hasPending(MetricClarificationPo state) {
        // 待选择、已确认待重读、失效待重查均绑定数据源。
        return state.getDatasourceId() != 0;
    }

    private Optional<MetricClarificationPo> resolvedState(ToolCallContext context) {
        // 常规查询只读一次。只有遇到待选项才开启短事务，锁定并重新读取最新状态。
        var current = mapper.find(context.userId(), context.sessionId(), false);
        if (current.filter(this::hasPending).isEmpty()) return current;

        // 执行入口只允许清理已撤权或停用的数据源。候选变化不能因重试而解锁。
        var checked =
                transactions.execute(
                        status -> {
                            var locked = mapper.find(context.userId(), context.sessionId(), true);
                            locked.filter(this::hasPending)
                                    .ifPresent(state -> checkAccess(state, context));
                            return locked;
                        });
        if (checked == null || checked.filter(this::hasPending).isPresent()) throw required();
        return checked;
    }

    @Override
    public void requireConfirmed(
            ToolCallContext context, Integer datasourceId, List<MetricChoiceBo> versions) {
        var known =
                resolvedState(context)
                        .map(s -> converter.readVersions(s.getResolvedMetricsJson()))
                        .orElseGet(Map::of);
        requireVersions(known, datasourceId, versions);
    }

    private void confirm(MetricClarificationPo state, String metricKey) {
        state.setConfirmedMetricKey(metricKey);
        state.setQuestionToolCallId("");
        save(state);
    }

    /** 授权复核与状态清理持有同一会话行锁，切换本轮数据源不能替代用户确认。 */
    private Optional<UserContextBo> checkAccess(
            MetricClarificationPo state, ToolCallContext context) {
        var user = permissions.user(context.userId());
        var source = state.getDatasourceId();
        if (permissions.has(user, PermissionEnum.SEMANTIC_METRIC_READ)
                && dataPermissions.accessibleDatasourceIds(user).contains(source)) {
            if (!context.datasourceIds().contains(source)) throw required();
            return Optional.of(user);
        }
        clear(state);
        save(state);
        logInvalidation(context, source, "revoked");
        return Optional.empty();
    }

    /** 候选、独立命中或已选项有任一失效，作废整轮确认，保留原问题重查约束。 */
    private Map<MetricChoiceBo, MetricResolutionBo> verify(
            MetricClarificationPo state, Pending pending, ToolCallContext context) {
        var user = checkAccess(state, context);
        if (user.isEmpty() || pending.groups().isEmpty()) return Map.of();
        var source = state.getDatasourceId();
        if (metrics.searchVersion(source).filter(v -> v == pending.searchVersion()).isPresent()) {
            var scope = dataPermissions.loadScope(user.get(), source);
            var keys = pending.all().map(MetricChoiceBo::metricKey).distinct().toList();
            var available =
                    converter.byChoice(definitions.readableDefinitions(source, keys, scope));
            // ID、key、依赖闭包版本均匹配才接受旧问题的回复，防止同名重建或编号漂移。
            if (pending.all().allMatch(available::containsKey)) return available;
        }
        savePending(state, Pending.restart(pending.hintHash()));
        logInvalidation(context, source, "restart");
        return Map.of();
    }

    private void logInvalidation(ToolCallContext context, Integer source, String reason) {
        TransactionUtils.afterCommit(
                () ->
                        log.warn(
                                "Metric clarification invalidated: userId={}, sessionId={},"
                                        + " datasourceId={}, reason={}",
                                identifier(context.userId()),
                                identifier(context.sessionId()),
                                identifier(source),
                                reason));
    }

    private MetricClarificationPo lockState(ToolCallContext context) {
        var initial = converter.initialState(context);
        clear(initial);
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
                .message("请先完成当前会话的指标澄清，确认前不能执行数据操作")
                .hint("在原数据源仅用原始 hint 重新检索，按返回状态完成确认和重读。")
                .toException();
    }
}
