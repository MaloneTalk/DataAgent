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

import static io.github.malonetalk.common.SemanticConstants.METRIC_HINT_LIMIT;
import static io.github.malonetalk.helper.metric.MetricClarificationHelper.advance;
import static io.github.malonetalk.helper.metric.MetricClarificationHelper.clear;
import static io.github.malonetalk.helper.metric.MetricClarificationHelper.refresh;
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
import io.github.malonetalk.model.bo.MetricChoiceBo.Pending;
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
        if (hint.filter(h -> h.length() > METRIC_HINT_LIMIT).isPresent())
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("指标检索 hint 最多 " + METRIC_HINT_LIMIT + " 个字符")
                    .toException();
        var state = lockState(context);
        if (hasCandidates(state)) {
            var refreshed = refreshPending(state, context);
            if (refreshed.status() == RefreshStatus.INVALIDATED)
                return prompts.invalidated(datasourceId);
            if (!datasourceId.equals(state.getDatasourceId())) throw required();
            var pending = advance(refreshed.choices(), state.getConfirmedMetricKey(), metricKey);
            if (!pending.groups().isEmpty()) {
                // 仅切组时保存新标识，最后一组与已读版本一并提交。
                if (!pending.choiceId().equals(refreshed.choices().choiceId()))
                    savePending(state, pending);
                var current = converter.currentGroup(pending, refreshed.available());
                return prompts.ambiguous(datasourceId, current, externalChoiceId(context, pending));
            }
            var resolved =
                    pending.selected().stream()
                            .map(c -> refreshed.available().get(c.id()))
                            .toList();
            return resolved(state, context, user, resolved, pending.selected(), hint);
        }

        var lookup = metrics.lookupCaliber(datasourceId, metricKey, hint, user);
        if (lookup.status() == MetricLookupBo.Status.NOT_FOUND)
            return prompts.notFound(datasourceId, lookup);
        if (!lookup.requiresClarification()) {
            var selected = lookup.resolutions().stream().map(converter::toChoice).toList();
            return resolved(state, context, user, lookup.resolutions(), selected, hint);
        }
        // 与检索共用事务快照，新增同名指标、改名或修改别名后整轮重新检索。
        var choices =
                converter.toPending(lookup, metrics.searchVersion(datasourceId).orElseThrow());
        var versions = converter.readVersions(state.getResolvedMetricsJson());
        // 新歧义使冲突候选的旧确认失效，禁止用先前读取过的另一个 key 跳过本次选择。
        choices.groups().stream()
                .flatMap(group -> group.candidates().stream())
                .forEach(c -> versions.remove(versionKey(datasourceId, c)));
        converter.setVersions(state, versions);
        state.setDatasourceId(datasourceId);
        savePending(state, choices);
        return prompts.ambiguous(
                datasourceId, lookup.conflicts().get(0), externalChoiceId(context, choices));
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
        var evidence = new ArrayList<MetricUse>();
        boolean changed = hasCandidates(state);
        for (int i = 0; i < selected.size(); i++) {
            var version = selected.get(i);
            var old = versions.put(versionKey(datasourceId, version), version);
            if (!version.equals(old)) changed = true;
            if (context.execution().isPresent())
                evidence.add(metricConverter.toResolvedUse(resolved.get(i).root(), version));
        }
        if (changed) {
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
                evidence);
    }

    private void savePending(MetricClarificationPo state, Pending pending) {
        converter.setCandidates(state, pending);
        resetChoice(state);
        save(state);
    }

    /** Replaces a pending chat question with server-owned options before it reaches the client. */
    @Transactional(isolation = Isolation.REPEATABLE_READ)
    @Override
    public Optional<String> prepareQuestion(ToolCallContext context, String toolCallId) {
        var locked =
                mapper.find(context.userId(), context.sessionId(), true)
                        .filter(this::hasCandidates);
        if (locked.isEmpty()) return Optional.empty();
        var state = locked.get();
        var refreshed = refreshPending(state, context);
        if (refreshed.status() == RefreshStatus.INVALIDATED)
            return Optional.of(MetricPromptConverter.RESTART);
        if (!state.getConfirmedMetricKey().isEmpty()) return Optional.empty();
        state.setQuestionToolCallId(toolCallId);
        save(state);
        var current = converter.currentGroup(refreshed.choices(), refreshed.available());
        return Optional.of(prompts.formatChoiceQuestion(current));
    }

    /** Only replies to the specific server-owned metric question can acknowledge a chat choice. */
    @Transactional(isolation = Isolation.REPEATABLE_READ)
    @Override
    public Optional<String> acceptUserReply(
            ToolCallContext context, String toolCallId, String reply) {
        var locked = mapper.find(context.userId(), context.sessionId(), true);
        if (locked.isEmpty()) return Optional.empty();
        var state = locked.get();
        String question = state.getQuestionToolCallId();
        if (question.isEmpty() || !question.equals(toolCallId)) return Optional.empty();

        // 先复核原问题，候选变更后不能用旧编号选择新候选。
        var refreshed = refreshPending(state, context);
        if (refreshed.status() != RefreshStatus.UNCHANGED)
            return Optional.of(MetricPromptConverter.RESTART);
        var selected = selectChoice(refreshed.choices().current(), reply);
        if (selected.isEmpty()) {
            state.setQuestionToolCallId("");
            save(state);
            return Optional.of("尚未确认指标，请重新调用 ask_user，要求用户回复候选编号或完整 metricKey。");
        }
        var key = selected.get().metricKey();
        confirm(state, key);
        return Optional.of(
                "用户已明确选择 metricKey="
                        + key
                        + "。请同时传入此 metric_key 和原始 hint 重读。若仍为 AMBIGUOUS，用 ask_user 询问当前组，取得"
                        + " RESOLVED 后再继续。");
    }

    /** 显式用户选择确认，通过外部 CLI 工具暴露，不注册到内置聊天 Agent。 */
    @Transactional(isolation = Isolation.REPEATABLE_READ)
    @Override
    public boolean confirmChoice(ToolCallContext context, String choiceId, String metricKey) {
        var locked =
                mapper.find(context.userId(), context.sessionId(), true)
                        .filter(this::hasCandidates);
        if (locked.isEmpty()) return false;
        var state = locked.get();
        var refreshed = refreshPending(state, context);
        // 迟到的重试不能确认下一组，即使两个组共享相同 key。正常返回以提交失效清理。
        if (refreshed.status() != RefreshStatus.UNCHANGED
                || !refreshed.choices().choiceId().equals(choiceId)) return false;
        if (!state.getConfirmedMetricKey().isEmpty())
            return state.getConfirmedMetricKey().equalsIgnoreCase(metricKey.strip());
        String key = metricKey.strip();
        if (refreshed.choices().current().stream()
                .noneMatch(c -> c.metricKey().equalsIgnoreCase(key))) throw required();
        confirm(state, key);
        return true;
    }

    @Override
    public void requireResolved(ToolCallContext context) {
        resolvedState(context);
    }

    private boolean hasCandidates(MetricClarificationPo state) {
        // 只有待选期间绑定数据源，clear 与 clearSession 均重置为 0。
        return state.getDatasourceId() != 0;
    }

    private Optional<MetricClarificationPo> resolvedState(ToolCallContext context) {
        // 常规查询只读一次。只有遇到待选项才开启短事务，锁定并重新读取最新状态。
        var current = mapper.find(context.userId(), context.sessionId(), false);
        if (current.filter(this::hasCandidates).isEmpty()) return current;

        // 候选刷新必须在拒绝执行或拒绝旧版本前提交，避免业务异常回滚已完成的失效清理。
        var recovery = new TransactionTemplate(transactionManager);
        recovery.setIsolationLevel(Isolation.REPEATABLE_READ.value());
        var checked =
                recovery.execute(
                        status -> {
                            var locked = mapper.find(context.userId(), context.sessionId(), true);
                            if (locked.filter(this::hasCandidates).isEmpty())
                                return new Checked(locked, false);
                            var result = refreshPending(locked.orElseThrow(), context);
                            return new Checked(
                                    locked, result.status() == RefreshStatus.INVALIDATED);
                        });
        if (checked == null || checked.state().filter(this::hasCandidates).isPresent())
            throw required();
        if (checked.restart())
            throw BusinessErrorBuilder.forType(ErrorType.METRIC_RESOLUTION_STALE)
                    .message(MetricPromptConverter.RESTART)
                    .hint("请按原问题重新检索指标。")
                    .toException();
        return checked.state();
    }

    private record Checked(Optional<MetricClarificationPo> state, boolean restart) {}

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

    private void confirm(MetricClarificationPo state, String metricKey) {
        state.setConfirmedMetricKey(metricKey);
        state.setQuestionToolCallId("");
        save(state);
    }

    private enum RefreshStatus {
        UNCHANGED,
        UPDATED,
        INVALIDATED
    }

    private record Refreshed(
            Pending choices, Map<Integer, MetricResolutionBo> available, RefreshStatus status) {}

    /** 先检查权限，再检查检索版本和各定义版本。切换本轮数据源不能代替用户确认。 */
    private Refreshed refreshPending(MetricClarificationPo state, ToolCallContext context) {
        var stored = converter.read(state.getCandidatesJson());
        if (stored.groups().isEmpty()) return invalidate(state, context);
        var user = permissions.user(context.userId());
        int source = state.getDatasourceId();
        if (!permissions.has(user, PermissionEnum.SEMANTIC_METRIC_READ)
                || !dataPermissions.accessibleDatasourceIds(user).contains(source)) {
            return invalidate(state, context);
        }
        // 只复核旧 key 无法发现新增同名指标或已移除的别名。
        if (metrics.searchVersion(source).filter(v -> v == stored.searchVersion()).isEmpty()) {
            return invalidate(state, context);
        }
        var keys =
                stored.all()
                        .distinct()
                        .collect(Collectors.toMap(MetricChoiceBo::id, MetricChoiceBo::metricKey));
        var scope = dataPermissions.loadScope(user, source);
        // 只按原 ID 恢复，删除后重建的同名 key 不能代替原指标。
        var available =
                definitions.readableDefinitions(source, List.copyOf(keys.values()), scope).stream()
                        .filter(
                                r ->
                                        r.root()
                                                .getMetricKey()
                                                .equalsIgnoreCase(keys.get(r.root().getId())))
                        .collect(Collectors.toMap(r -> r.root().getId(), r -> r));
        // 即使本轮未选原数据源，也可核实候选是否已全部失效。仍有效则继续阻塞且不返回详情。
        if (!available.isEmpty() && !context.datasourceIds().contains(source)) throw required();
        var versions =
                available.values().stream()
                        .collect(Collectors.toMap(r -> r.root().getId(), converter::toChoice));
        var choices = refresh(stored, versions);
        if (choices.groups().isEmpty()) return invalidate(state, context);
        if (choices.equals(stored))
            return new Refreshed(stored, available, RefreshStatus.UNCHANGED);
        savePending(state, choices);
        return new Refreshed(choices, available, RefreshStatus.UPDATED);
    }

    private Refreshed invalidate(MetricClarificationPo state, ToolCallContext context) {
        int source = state.getDatasourceId();
        clear(state);
        save(state);
        log.warn(
                "Metric clarification invalidated: userId={}, sessionId={}, datasourceId={}",
                LogValueUtils.identifier(context.userId()),
                LogValueUtils.identifier(context.sessionId()),
                LogValueUtils.identifier(source));
        return new Refreshed(Pending.EMPTY, Map.of(), RefreshStatus.INVALIDATED);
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
                .message("请先确认当前会话的指标口径，再用 metric_key 取得 RESOLVED；确认前不能执行数据操作")
                .toException();
    }
}
