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

import com.baomidou.mybatisplus.core.metadata.IPage;
import io.github.malonetalk.model.bo.AccessScope;
import io.github.malonetalk.model.bo.AnswerProvenanceBo.DataEvidenceBo;
import io.github.malonetalk.model.bo.ChatStreamEvent;
import io.github.malonetalk.model.dto.DataEvidencePageQuery;
import java.util.List;

/** 回答证据业务契约；实现与事务边界位于 impl 包。 */
public interface AnswerProvenanceService {

    /** 删除指定会话关联的回答证据。 */
    void deleteSession(String sessionId);

    /** 按指定访问范围和筛选条件分页读取数据证据。 */
    IPage<DataEvidenceBo> getPage(DataEvidencePageQuery query, AccessScope scope);

    /**
     * 锁定当前回答证据后合并本次工具事件并保存，私有 SQL 来源只从当前用户的会话快照读取。
     *
     * @param sessionId 已校验归属的当前会话 ID
     * @param userId 当前执行用户 ID，用于限制结果快照归属
     * @param answerId 当前回答 ID
     * @param events 当前回答已发生的工具调用与结果事件
     * @param status 回答完成状态，中断时仍保存已完成工具的证据
     */
    void save(
            String sessionId,
            int userId,
            String answerId,
            List<ChatStreamEvent> events,
            String status);
}
