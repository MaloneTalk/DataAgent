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
package io.github.malonetalk.service.semantic;

import io.github.malonetalk.model.bo.PageResponse;
import io.github.malonetalk.model.bo.PhysicalTableCandidateResponse;
import io.github.malonetalk.model.bo.SyncTableSemanticsResponse;
import io.github.malonetalk.model.dto.PhysicalTableCandidatePageQuery;
import io.github.malonetalk.model.dto.RefreshPhysicalStatusRequest;
import io.github.malonetalk.model.dto.SyncTableSemanticsRequest;

/** 语义同步业务契约；实现与事务边界位于 impl 包。 */
public interface SemanticSyncService {

    /** 分页列出尚可纳入语义层的物理表和视图。 */
    PageResponse<PhysicalTableCandidateResponse> getPhysicalTableCandidates(
            PhysicalTableCandidatePageQuery query);

    /** 读取物理结构并协调差异计算和事务写入。 */
    SyncTableSemanticsResponse syncTables(SyncTableSemanticsRequest request);

    /** 刷新已同步对象的物理存在状态，不覆盖用户维护的语义。 */
    SyncTableSemanticsResponse refreshPhysicalStatus(RefreshPhysicalStatusRequest request);
}
