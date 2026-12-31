/*
 * Copyright (C) 2026-2027 github.com/MaloneTalk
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
package io.github.malonetalk.service.provenance.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.malonetalk.annotation.OperationLog;
import io.github.malonetalk.enums.SqlFeedbackVote;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.mapper.AnswerProvenanceMapper;
import io.github.malonetalk.mapper.SqlFeedbackMapper;
import io.github.malonetalk.mapper.UserSessionMapper;
import io.github.malonetalk.model.bo.AccessScope;
import io.github.malonetalk.model.bo.AnswerProvenanceBo;
import io.github.malonetalk.model.bo.AnswerProvenanceBo.DataEvidenceBo;
import io.github.malonetalk.model.bo.AnswerProvenanceBo.SqlFeedbackBo;
import io.github.malonetalk.model.bo.ChatStreamEvent;
import io.github.malonetalk.model.converter.AnswerProvenanceConverter;
import io.github.malonetalk.model.converter.SqlFeedbackConverter;
import io.github.malonetalk.model.dto.DataEvidencePageQuery;
import io.github.malonetalk.model.dto.SqlFeedbackRequest;
import io.github.malonetalk.model.po.AnswerProvenancePo;
import io.github.malonetalk.model.po.SqlFeedbackPo;
import io.github.malonetalk.service.permission.SessionOwnershipService;
import io.github.malonetalk.service.provenance.AnswerProvenanceBuilderService;
import io.github.malonetalk.service.provenance.AnswerProvenanceService;
import io.github.malonetalk.service.provenance.EvidenceAccessService;
import io.github.malonetalk.utils.PageQueryUtils;
import io.github.malonetalk.utils.SemanticUtils;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** 回答证据的持久化与按访问范围查询；对外响应模型由 Controller 边界转换。 */
@Service
@RequiredArgsConstructor
public class AnswerProvenanceServiceImpl implements AnswerProvenanceService {

    private final AnswerProvenanceMapper provenanceMapper;
    private final AnswerProvenanceConverter provenanceConverter;
    private final AnswerProvenanceBuilderService evidenceBuilder;
    private final UserSessionMapper userSessionMapper;
    private final EvidenceAccessService access;
    private final SessionOwnershipService ownership;
    private final SqlFeedbackMapper feedbackMapper;
    private final SqlFeedbackConverter feedbackConverter;

    @Override
    public void deleteSession(String sessionId) {
        provenanceMapper.deleteBySessionId(sessionId);
    }

    /** 先限制可见会话，再分页。整页共用同一权限视图和 MyBatis 会话，避免逐条重复查询相同授权。 */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public IPage<DataEvidenceBo> getPage(
            DataEvidencePageQuery query, AccessScope scope, int viewerId) {
        int pageNumber = PageQueryUtils.resolvePage(query.page());
        int pageSize = PageQueryUtils.resolvePageSize(query.pageSize());
        String sessionId = SemanticUtils.trimToNull(query.sessionId());
        var candidates = Optional.ofNullable(sessionId).stream().toList();
        List<String> sessionIds =
                scope.userId()
                        .map(id -> userSessionMapper.selectSessionIdsByUserId(id, candidates))
                        .orElse(null);
        if (sessionIds != null
                && (sessionIds.isEmpty() || sessionId != null && !sessionIds.contains(sessionId))) {
            return new Page<>(pageNumber, pageSize);
        }

        IPage<AnswerProvenancePo> page =
                provenanceMapper.selectPage(
                        new Page<>(pageNumber, pageSize),
                        sessionId,
                        SemanticUtils.trimToNull(query.answerId()),
                        sessionId == null ? sessionIds : null);
        var evidence =
                page.getRecords().stream()
                        .flatMap(record -> provenanceConverter.toEvidence(record).stream())
                        .toList();
        return new Page<DataEvidenceBo>(pageNumber, pageSize, page.getTotal())
                .setRecords(withFeedback(evidence, scope, viewerId));
    }

    /** 按页批量读取投票，全量审计时额外批量核对本页会话的真实归属。 */
    private List<DataEvidenceBo> withFeedback(
            List<DataEvidenceBo> rows, AccessScope scope, int viewerId) {
        if (rows.isEmpty()) return rows;
        // 全量审计可查看其他人的历史详情，但只有本人的回答需要核验评价资格。
        boolean auditAll = scope.userId().isEmpty();
        var pageSessions = rows.stream().map(DataEvidenceBo::sessionId).distinct().toList();
        var owned =
                auditAll
                        ? Set.copyOf(
                                userSessionMapper.selectSessionIdsByUserId(viewerId, pageSessions))
                        : Set.copyOf(pageSessions);
        var candidates =
                auditAll
                        ? rows.stream()
                                .filter(
                                        row ->
                                                owned.contains(row.sessionId())
                                                        && !row.evidence()
                                                                .sqlExecutions()
                                                                .isEmpty())
                                .toList()
                        : rows;
        var verified = access.verifiedAnswerIds(candidates, scope.userId().orElse(viewerId));
        // 未核实来源的普通用户记录仍需裁剪。管理员保留审计内容和历史评价，只读展示。
        var visible =
                auditAll
                        ? rows
                        : rows.stream()
                                .map(
                                        row ->
                                                verified.contains(row.answerId())
                                                        ? row
                                                        : provenanceConverter.restricted(row))
                                .toList();
        var ids =
                visible.stream()
                        .filter(row -> !row.evidence().sqlExecutions().isEmpty())
                        .map(DataEvidenceBo::answerId)
                        .toList();
        Map<String, List<SqlFeedbackPo>> votes =
                ids.isEmpty()
                        ? Map.of()
                        : feedbackMapper.selectByAnswerIds(ids).stream()
                                .collect(Collectors.groupingBy(SqlFeedbackPo::getAnswerId));
        return visible.stream()
                .map(
                        row ->
                                feedbackConverter.withFeedback(
                                        row,
                                        owned.contains(row.sessionId()),
                                        verified.contains(row.answerId()),
                                        feedbackCallIds(row),
                                        votes.getOrDefault(row.answerId(), List.of())))
                .toList();
    }

    /** 续接回答时可能出现重复的调用 ID，只有唯一、成功且有 SQL 原文的查询可以被评价。 */
    private Set<String> feedbackCallIds(DataEvidenceBo row) {
        Set<String> seen = new HashSet<>();
        Set<String> eligible = new HashSet<>();
        for (var sql : row.evidence().sqlExecutions()) {
            String id = sql.callId();
            if (id == null || id.isBlank() || id.length() > 255 || !id.equals(id.strip())) continue;
            if (!seen.add(id)) {
                eligible.remove(id);
            } else if ("SUCCESS".equals(sql.status())
                    && sql.sql() != null
                    && !sql.sql().isBlank()) {
                eligible.add(id);
            }
        }
        return eligible;
    }

    @Override
    @OperationLog(
            value = "evidence.sql_feedback",
            userId = "#userId",
            sessionId = "#request.sessionId()",
            resourceId = "#request.answerId() + ':' + #request.callId()")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public SqlFeedbackBo setSqlFeedback(int userId, SqlFeedbackRequest request) {
        var feedback = feedbackConverter.toPo(request, userId);
        // 超级管理员也不能代评。写入时按本人范围重验快照、数据权限和指标版本。
        var scope = AccessScope.ownedBy(userId);
        ownership.requireOwnership(scope, request.sessionId());
        // 与回答续接共用证据行锁，等待锁后读到最新已提交的投票，避免并发首次提交重复写入。
        var stored =
                Optional.ofNullable(
                                provenanceMapper.selectForUpdateBySessionIdAndAnswerId(
                                        request.sessionId(), request.answerId()))
                        .filter(
                                row ->
                                        request.sessionId().equals(row.getSessionId())
                                                && request.answerId().equals(row.getAnswerId()))
                        .orElseThrow(
                                () ->
                                        BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                                                .toException());
        var candidates =
                provenanceConverter
                        .toEvidence(stored)
                        .filter(row -> feedbackCallIds(row).contains(request.callId()))
                        .stream()
                        .toList();
        if (!access.verifiedAnswerIds(candidates, userId).contains(request.answerId())) {
            throw BusinessErrorBuilder.forType(ErrorType.SQL_FEEDBACK_UNAVAILABLE).toException();
        }

        var existing =
                Optional.ofNullable(
                        feedbackMapper.selectByCall(request.answerId(), request.callId()));
        if (existing.isEmpty()) {
            if (feedback.getVote() == SqlFeedbackVote.NONE) return SqlFeedbackBo.NONE;
            feedbackMapper.insert(feedback);
            return feedbackConverter.toBo(feedback);
        }
        var current = existing.get();
        if (current.getUserId() != userId || !request.sessionId().equals(current.getSessionId())) {
            throw BusinessErrorBuilder.forType(ErrorType.SQL_FEEDBACK_UNAVAILABLE).toException();
        }
        if (current.getVote() != feedback.getVote()) {
            current.setVote(feedback.getVote());
            feedbackMapper.updateById(current);
        }
        return feedbackConverter.toBo(current);
    }

    @Transactional
    @Override
    public void save(
            String sessionId,
            int userId,
            String answerId,
            List<ChatStreamEvent> events,
            String status) {
        var stored =
                Optional.ofNullable(
                        provenanceMapper.selectForUpdateBySessionIdAndAnswerId(
                                sessionId, answerId));
        evidenceBuilder
                .build(sessionId, userId, events, status, stored.flatMap(provenanceConverter::toBo))
                .ifPresent(evidence -> persist(sessionId, answerId, evidence, stored.isPresent()));
    }

    private void persist(
            String sessionId, String answerId, AnswerProvenanceBo evidence, boolean exists) {
        AnswerProvenancePo provenance = provenanceConverter.toPo(sessionId, answerId, evidence);
        if (exists) {
            provenanceMapper.updateBySessionIdAndAnswerId(provenance);
        } else {
            provenanceMapper.insert(provenance);
        }
    }
}
