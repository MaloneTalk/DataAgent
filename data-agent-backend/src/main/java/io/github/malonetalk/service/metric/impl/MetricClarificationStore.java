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
import static io.github.malonetalk.helper.metric.MetricClarificationHelper.required;
import static io.github.malonetalk.helper.metric.MetricClarificationHelper.resetChoice;
import static io.github.malonetalk.utils.LogValueUtils.identifier;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.helper.metric.MetricClarificationHelper;
import io.github.malonetalk.mapper.MetricClarificationMapper;
import io.github.malonetalk.model.bo.MetricChoiceBo.Pending;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.converter.MetricChoiceConverter;
import io.github.malonetalk.model.po.MetricClarificationPo;
import io.github.malonetalk.service.metric.MetricQueryService;
import io.github.malonetalk.service.permission.DataPermissionService;
import io.github.malonetalk.service.permission.PermissionService;
import io.github.malonetalk.utils.TransactionUtils;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** 会话状态的加锁、权限复核与持久化。修改由澄清服务的事务包围，执行前复核只在需要时加锁。 */
@Component
@RequiredArgsConstructor
@Slf4j
class MetricClarificationStore {
    private final MetricClarificationMapper mapper;
    private final MetricChoiceConverter converter;
    private final TransactionTemplate transactions;
    private final PermissionService permissions;
    private final DataPermissionService dataPermissions;
    private final MetricQueryService metrics;

    void clearSession(String sessionId) {
        mapper.update(
                Wrappers.<MetricClarificationPo>lambdaUpdate()
                        .eq(MetricClarificationPo::getSessionId, sessionId)
                        .set(MetricClarificationPo::getDatasourceId, 0)
                        .set(MetricClarificationPo::getCandidatesJson, "[]")
                        .set(MetricClarificationPo::getResolvedMetricsJson, "{}")
                        .set(MetricClarificationPo::getConfirmedMetricKey, "")
                        .set(MetricClarificationPo::getQuestionToolCallId, ""));
    }

    MetricClarificationPo lockState(ToolCallContext context) {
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

    void save(MetricClarificationPo state) {
        if (mapper.updateById(state) != 1) {
            throw BusinessErrorBuilder.forType(ErrorType.DATA_CONFLICT)
                    .message("指标选择状态发生变化，请重试")
                    .toException();
        }
    }

    Optional<MetricClarificationPo> lockPending(ToolCallContext context) {
        return mapper.find(context.userId(), context.sessionId(), true)
                .filter(MetricClarificationHelper::hasPending);
    }

    void savePending(MetricClarificationPo state, Pending pending) {
        converter.setCandidates(state, pending);
        resetChoice(state);
        save(state);
    }

    /** 旧候选没有组标识。持锁绑定一次，同时作废旧确认和旧提问，随后按当前权限复核版本。 */
    Pending loadPending(MetricClarificationPo state) {
        var pending = converter.read(state.getCandidatesJson());
        if (!pending.hintHash().isEmpty() || !pending.choiceId().isEmpty()) return pending;
        var bound =
                pending.groups().isEmpty()
                        ? Pending.cancelRequest()
                        : Pending.start(
                                metrics.searchVersion(state.getDatasourceId()).orElse(0L),
                                "",
                                "",
                                List.of(),
                                pending.groups());
        if (bound.cancelRequired()) invalidate(state, bound, "unreadable");
        else savePending(state, bound);
        return bound;
    }

    void discard(MetricClarificationPo state) {
        clear(state);
        save(state);
    }

    void confirm(MetricClarificationPo state, String metricKey) {
        state.setConfirmedMetricKey(metricKey);
        state.setQuestionToolCallId("");
        save(state);
    }

    Optional<MetricClarificationPo> resolvedState(ToolCallContext context) {
        // 常规查询只读一次。只有遇到待选项才开启短事务，锁定并重新读取最新状态。
        var current = mapper.find(context.userId(), context.sessionId(), false);
        if (current.filter(MetricClarificationHelper::hasPending).isEmpty()) return current;

        // 执行入口只允许清理已撤权或停用的数据源。候选变化不能因重试而解锁。
        var checked =
                transactions.execute(
                        status -> {
                            var locked = mapper.find(context.userId(), context.sessionId(), true);
                            if (locked.filter(MetricClarificationHelper::hasPending).isPresent())
                                access(locked.get(), context);
                            return locked;
                        });
        if (checked == null || checked.filter(MetricClarificationHelper::hasPending).isPresent())
            throw required();
        return checked;
    }

    record Access(UserContextBo user, boolean dimensions) {}

    /** 持锁后只读一次当前角色及功能权限。撤权可以清除待选状态，仅切换会话数据源则仍须确认。 */
    Optional<Access> access(MetricClarificationPo state, ToolCallContext context) {
        var user = permissions.user(context.userId());
        var codes = permissions.codes(user);
        boolean canRead = codes.contains(PermissionEnum.SEMANTIC_METRIC_READ.getCode());
        if (MetricClarificationHelper.hasPending(state)) {
            var source = state.getDatasourceId();
            if (!canRead || !dataPermissions.accessibleDatasourceIds(user).contains(source)) {
                discard(state);
                logInvalidation(state, source, "revoked");
                return Optional.empty();
            }
            if (!context.datasourceIds().contains(source)) throw required();
        } else if (!canRead) {
            throw BusinessErrorBuilder.forType(ErrorType.FORBIDDEN).toException();
        }
        return Optional.of(
                new Access(user, codes.contains(PermissionEnum.DATA_SCHEMA_READ.getCode())));
    }

    void invalidate(MetricClarificationPo state, Pending replacement, String reason) {
        savePending(state, replacement);
        logInvalidation(state, state.getDatasourceId(), reason);
    }

    private void logInvalidation(MetricClarificationPo state, Integer source, String reason) {
        TransactionUtils.afterCommit(
                () ->
                        log.warn(
                                "Metric clarification invalidated: userId={}, sessionId={},"
                                        + " datasourceId={}, reason={}",
                                identifier(state.getUserId()),
                                identifier(state.getSessionId()),
                                identifier(source),
                                reason));
    }
}
