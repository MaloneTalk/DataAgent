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
package io.github.malonetalk.service.asset.impl;

import io.github.malonetalk.entity.Report;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.mapper.ReportMapper;
import io.github.malonetalk.model.holder.UserContextHolder;
import io.github.malonetalk.service.asset.ReportQueryService;
import io.github.malonetalk.service.asset.ReportService;
import io.github.malonetalk.service.session.SessionOwnershipService;
import io.github.malonetalk.utils.RequestAssertUtils;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** 报告写入与删除。读取由 ReportQueryService 承担，删除仅依赖原子的会话归属检查。 */
@Service
@RequiredArgsConstructor
public class ReportServiceImpl implements ReportService {

    private final ReportMapper reportMapper;
    private final UserContextHolder holder;
    private final SessionOwnershipService sessions;
    private final ReportQueryService queries;

    @Override
    public int create(String sessionId, String title, String content) {
        RequestAssertUtils.requireNotBlank(sessionId, "sessionId cannot be blank.");
        RequestAssertUtils.requireNotBlank(title, "report title cannot be blank.");
        RequestAssertUtils.requireNotBlank(content, "report content cannot be blank.");
        Report report = new Report();
        report.setSessionId(sessionId);
        report.setTitle(title);
        report.setContent(content);
        report.setIsDeleted(0);
        report.setCreateTime(LocalDateTime.now());
        report.setUpdateTime(LocalDateTime.now());
        if (reportMapper.insert(report) <= 0) {
            throw BusinessErrorBuilder.forType(ErrorType.OPERATION_FAILED)
                    .message("Failed to save report.")
                    .toException();
        }
        return report.getId();
    }

    @Override
    public void deleteById(Integer id) {
        RequestAssertUtils.requireNonNull(id, "id cannot be null.");
        sessions.requireOwnership(holder.requireAccessScope(), queries.findById(id).sessionId());
        int affected = reportMapper.deleteById(id);
        if (affected == 0) {
            throw reportNotFound(id);
        }
    }

    private BusinessException reportNotFound(Integer id) {
        return BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                .message("Report does not exist: id=" + id)
                .toException();
    }
}
