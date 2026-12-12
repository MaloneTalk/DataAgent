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

import io.github.malonetalk.model.bo.AccessScope;
import io.github.malonetalk.model.bo.PageResponse;
import io.github.malonetalk.model.bo.ReportResponse;
import io.github.malonetalk.model.dto.ReportPageQuery;

/** 报告查询业务契约；实现与事务边界位于 impl 包。 */
public interface ReportQueryService {

    /**
     * 在 scope 指定的报告所属用户范围内，按 query 的会话、关键词和时间排序条件分页查询报告。
     * 自动补齐合法的页码和每页条数，返回报告展示数据及匹配总数。
     */
    PageResponse<ReportResponse> getReportPage(ReportPageQuery query, AccessScope scope);

    /**
     * 读取指定 ID 的报告内容和展示信息，ID 为空或报告不存在时拒绝。
     * 仅供已完成会话范围校验的内部调用方使用，本方法不单独执行归属鉴权。
     */
    ReportResponse findById(Integer id);
}
