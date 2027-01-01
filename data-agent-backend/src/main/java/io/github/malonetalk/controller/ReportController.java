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
import io.github.malonetalk.model.bo.ReportResponse;
import io.github.malonetalk.model.converter.BatchQueryConverter;
import io.github.malonetalk.model.dto.ReportPageQuery;
import io.github.malonetalk.model.holder.UserContextHolder;
import io.github.malonetalk.model.vo.BatchQueryVo;
import io.github.malonetalk.model.vo.ScalarVo;
import io.github.malonetalk.service.asset.ReportQueryService;
import io.github.malonetalk.service.asset.ReportService;
import io.github.malonetalk.utils.RequestAssertUtils;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@AllArgsConstructor
@RequestMapping("/api/reports")
public class ReportController {
    private final UserContextHolder users;

    private final ReportService reportService;
    private final ReportQueryService queries;

    @GetMapping
    @RequirePermission(PermissionEnum.ASSET_REPORT_READ)
    public BatchQueryVo<ReportResponse> findReports(@Valid ReportPageQuery query) {
        return BatchQueryConverter.toVo(queries.getReportPage(query, users.requireAccessScope()));
    }

    @DeleteMapping("/{id}")
    @RequirePermission(value = PermissionEnum.ASSET_REPORT_DELETE, secondFactorSensitive = true)
    public ScalarVo<Boolean> delete(@PathVariable Integer id) {
        RequestAssertUtils.requireNonNegative(id, "id must be non-negative.");
        reportService.deleteById(id, users.requireAccessScope());
        return new ScalarVo<>(true);
    }
}
