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

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.malonetalk.convertor.ReportConverter;
import io.github.malonetalk.entity.Report;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.mapper.ReportMapper;
import io.github.malonetalk.model.bo.PageResponse;
import io.github.malonetalk.model.bo.ReportResponse;
import io.github.malonetalk.model.dto.ReportPageQuery;
import io.github.malonetalk.model.holder.UserContextHolder;
import io.github.malonetalk.service.asset.ReportQueryService;
import io.github.malonetalk.utils.RequestAssertUtils;
import io.github.malonetalk.utils.SemanticUtils;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** 报告读取能力，不依赖会话加载和删除流程，供资产列表及历史消息渲染复用。 */
@Service
@RequiredArgsConstructor
public class ReportQueryServiceImpl implements ReportQueryService {
    private final ReportMapper reportMapper;
    private final UserContextHolder holder;
    private final ReportConverter reportConverter;

    @Override
    public PageResponse<ReportResponse> getReportPage(ReportPageQuery query) {
        int pageNumber = PageResponse.resolvePage(query.page());
        int pageSize = PageResponse.resolvePageSize(query.pageSize());
        boolean sortDescending = SemanticUtils.isDescendingSort(query.sortOrder());
        IPage<Report> page =
                reportMapper.selectPage(
                        new Page<>(pageNumber, pageSize),
                        new ReportPageQuery(
                                SemanticUtils.trimToNull(query.sessionId()),
                                pageNumber,
                                pageSize,
                                SemanticUtils.trimToNull(query.keyword()),
                                query.sortOrder()),
                        sortDescending,
                        holder.requireAccessScope().userId().orElse(null));
        List<ReportResponse> responses =
                page.getRecords().stream().map(reportConverter::toResponse).toList();
        return PageResponse.of(responses, page.getTotal(), pageNumber, pageSize);
    }

    /** 内部报告内容查询；会话历史调用方须先校验会话范围，不直接作为公开详情接口。 */
    @Override
    public ReportResponse findById(Integer id) {
        RequestAssertUtils.requireNonNull(id, "id cannot be null.");
        Report report = reportMapper.selectById(id);
        if (report == null) {
            throw reportNotFound(id);
        }
        return reportConverter.toResponse(report);
    }

    private BusinessException reportNotFound(Integer id) {
        return BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                .message("Report does not exist: id=" + id)
                .toException();
    }
}
