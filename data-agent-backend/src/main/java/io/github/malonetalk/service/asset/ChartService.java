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
package io.github.malonetalk.service.asset;

import io.agentscope.core.message.Msg;
import io.github.malonetalk.model.bo.ChartPayloadBo;
import io.github.malonetalk.model.bo.ChartSpecBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import java.util.List;

/** 图表业务契约；实现与事务边界位于 impl 包。 */
public interface ChartService {

    /**
     * 根据来源 resultId 重新授权并加载当前会话的完整结果，校验 spec 的图表字段、数据和载荷大小。
     * 在当前会话目录保存只含规格、归属和来源 ID 的图表描述，返回投影后的图表数据。
     */
    ChartPayloadBo generate(
            String resultId, ChartSpecBo spec, List<Msg> messages, ToolCallContext context);

    /**
     * 在当前 session 中按图表 resultId 读取已保存规格，检查用户与会话归属后重新授权来源结果，组装可展示图表。
     * 文件描述不存在时从 messages 兼容解析旧引用；只沿用旧规格和来源，不信任旧消息中的内联数据。
     */
    ChartPayloadBo resolve(String resultId, List<Msg> messages, ToolCallContext context);
}
