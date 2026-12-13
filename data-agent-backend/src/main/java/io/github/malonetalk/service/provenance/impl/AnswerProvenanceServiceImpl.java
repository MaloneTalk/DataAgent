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
package io.github.malonetalk.service.provenance.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.malonetalk.mapper.AnswerProvenanceMapper;
import io.github.malonetalk.mapper.UserSessionMapper;
import io.github.malonetalk.model.bo.AccessScope;
import io.github.malonetalk.model.bo.AnswerProvenanceBo;
import io.github.malonetalk.model.bo.AnswerProvenanceBo.DataEvidenceBo;
import io.github.malonetalk.model.bo.ChatStreamEvent;
import io.github.malonetalk.model.converter.AnswerProvenanceConverter;
import io.github.malonetalk.model.dto.DataEvidencePageQuery;
import io.github.malonetalk.model.po.AnswerProvenancePo;
import io.github.malonetalk.service.provenance.AnswerProvenanceService;
import io.github.malonetalk.utils.PageQueryUtils;
import io.github.malonetalk.utils.SemanticUtils;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 回答证据的持久化与按访问范围查询；对外响应模型由 Controller 边界转换。 */
@Service
@RequiredArgsConstructor
public class AnswerProvenanceServiceImpl implements AnswerProvenanceService {

    private final AnswerProvenanceMapper provenanceMapper;
    private final AnswerProvenanceConverter provenanceConverter;
    private final AnswerProvenanceHelper evidenceBuilder;
    private final UserSessionMapper userSessionMapper;

    @Override
    public void deleteSession(String sessionId) {
        provenanceMapper.deleteBySessionId(sessionId);
    }

    /** 先限制可见会话，再分页；本人没有会话时直接返回空页，不能退化成无条件查询。 */
    @Override
    public IPage<DataEvidenceBo> getPage(DataEvidencePageQuery query, AccessScope scope) {
        int pageNumber = PageQueryUtils.resolvePage(query.page());
        int pageSize = PageQueryUtils.resolvePageSize(query.pageSize());
        String sessionId = SemanticUtils.trimToNull(query.sessionId());
        List<String> sessionIds =
                scope.userId().map(userSessionMapper::selectSessionIdsByUserId).orElse(null);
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
        List<DataEvidenceBo> evidence =
                page.getRecords().stream()
                        .flatMap(
                                stored ->
                                        provenanceConverter
                                                .toBo(stored)
                                                .map(
                                                        value ->
                                                                new DataEvidenceBo(
                                                                        stored.getAnswerId(),
                                                                        stored.getSessionId(),
                                                                        value))
                                                .stream())
                        .toList();
        return new Page<DataEvidenceBo>(pageNumber, pageSize, page.getTotal()).setRecords(evidence);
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
