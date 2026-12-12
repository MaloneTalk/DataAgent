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
package io.github.malonetalk.service.provenance;

import io.github.malonetalk.model.bo.AccessScope;
import io.github.malonetalk.model.bo.AnswerProvenanceBo.DataEvidenceBo;
import io.github.malonetalk.model.bo.ChatStreamEvent;
import io.github.malonetalk.model.bo.PageResponse;
import io.github.malonetalk.model.dto.DataEvidencePageQuery;
import java.util.List;

/** 回答证据业务契约；实现与事务边界位于 impl 包。 */
public interface AnswerProvenanceService {

    /** 删除指定会话关联的回答证据。 */
    void deleteSession(String sessionId);

    /** 按指定访问范围和筛选条件分页读取数据证据。 */
    PageResponse<DataEvidenceBo> getPage(DataEvidencePageQuery query, AccessScope scope);

    /** 锁定当前回答证据后合并本次工具事件并保存，避免覆盖已有证据。 */
    void save(String sessionId, String answerId, List<ChatStreamEvent> events, String status);
}
