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
import io.github.malonetalk.model.bo.QuerySnapshotBo;
import io.github.malonetalk.model.po.AnswerProvenancePo;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/** 回答证据的来源授权与历史详情可见性。 */
public interface EvidenceAccessService {
    /**
     * 按同一用户、会话批量重验来源，只返回可读取的无行快照描述。
     * @param sessionId 当前会话
     * @param userId 证据所属用户
     * @param resultIds 已完成工具调用引用的结果 ID
     */
    Map<String, QuerySnapshotBo> authorizedSnapshots(
            String sessionId, int userId, Collection<String> resultIds);

    /**
     * 按当前授权裁剪一页历史证据，不改写已保存的审计记录。
     * @param records 已完成会话范围过滤的分页记录
     * @param scope 本人或超级管理员全量审计范围
     */
    List<DataEvidenceBo> visibleDetails(List<AnswerProvenancePo> records, AccessScope scope);
}
