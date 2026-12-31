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
package io.github.malonetalk.controller;

import io.github.malonetalk.annotation.RequirePermission;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.model.converter.BatchQueryConverter;
import io.github.malonetalk.model.converter.EvidenceResponseConverter;
import io.github.malonetalk.model.dto.DataEvidencePageQuery;
import io.github.malonetalk.model.dto.SqlFeedbackRequest;
import io.github.malonetalk.model.holder.UserContextHolder;
import io.github.malonetalk.model.vo.AnswerProvenanceVo.DataEvidenceVo;
import io.github.malonetalk.model.vo.AnswerProvenanceVo.SqlFeedbackVo;
import io.github.malonetalk.model.vo.BatchQueryVo;
import io.github.malonetalk.service.provenance.AnswerProvenanceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 数据证据查询与 SQL 评价入口，资产可见范围独立于会话的 read-all 权限。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/agent/evidence")
public class DataEvidenceController {
    private final AnswerProvenanceService provenance;
    private final UserContextHolder users;
    private final EvidenceResponseConverter converter;

    @GetMapping
    @RequirePermission(PermissionEnum.ASSET_EVIDENCE_READ)
    public BatchQueryVo<DataEvidenceVo> listDataEvidence(@Valid DataEvidencePageQuery query) {
        return BatchQueryConverter.toVo(
                provenance.getPage(query, users.requireAccessScope(), users.checkAndGet().userId()),
                converter::toVo);
    }

    @PutMapping("/sql-feedback")
    @RequirePermission({PermissionEnum.ASSET_EVIDENCE_READ, PermissionEnum.ASSET_EVIDENCE_FEEDBACK})
    public SqlFeedbackVo setSqlFeedback(@Valid @RequestBody SqlFeedbackRequest request) {
        return converter.toVo(provenance.setSqlFeedback(users.checkAndGet().userId(), request));
    }
}
