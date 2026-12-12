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
package io.github.malonetalk.service.asset;

import io.github.malonetalk.model.bo.PageResponse;
import io.github.malonetalk.model.bo.ReportResponse;
import io.github.malonetalk.model.dto.ReportPageQuery;

/** 报告查询业务契约；实现与事务边界位于 impl 包。 */
public interface ReportQueryService {

    /** 按当前用户可见范围分页查询报告。 */
    PageResponse<ReportResponse> getReportPage(ReportPageQuery query);

    /** 按 ID 查询记录，返回约定的业务数据。 */
    ReportResponse findById(Integer id);
}
