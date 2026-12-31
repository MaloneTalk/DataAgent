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
package io.github.malonetalk.service.provenance;

import io.github.malonetalk.model.bo.AnswerProvenanceBo;
import io.github.malonetalk.model.bo.ChatStreamEvent;
import java.util.List;
import java.util.Optional;

/** 根据工具事件和已授权快照构建回答证据。 */
public interface AnswerProvenanceBuilderService {
    /**
     * 关联调用与结果、解析血缘并合并已有证据，没有数据工具调用且无旧证据时返回空。
     * @param sessionId 当前会话
     * @param userId 当前用户
     * @param events 本轮工具事件
     * @param status 回答状态
     * @param previous 同一回答中断前保存的证据
     */
    Optional<AnswerProvenanceBo> build(
            String sessionId,
            int userId,
            List<ChatStreamEvent> events,
            String status,
            Optional<AnswerProvenanceBo> previous);
}
