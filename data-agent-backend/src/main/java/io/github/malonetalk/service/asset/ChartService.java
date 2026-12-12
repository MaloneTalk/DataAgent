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

import io.agentscope.core.message.Msg;
import io.github.malonetalk.model.bo.ChartPayloadBo;
import io.github.malonetalk.model.bo.ChartSpecBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import java.util.List;

/** 图表业务契约；实现与事务边界位于 impl 包。 */
public interface ChartService {

    /** 从已授权的查询结果生成图表数据，不执行新的 SQL。 */
    ChartPayloadBo generate(
            String resultId, ChartSpecBo spec, List<Msg> messages, ToolCallContext context);

    /** 从会话中读取已有图表，并按当前权限重新验证其来源结果。 */
    ChartPayloadBo resolve(String resultId, List<Msg> messages, ToolCallContext context);
}
