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
package io.github.malonetalk.service.session;

import io.agentscope.core.message.Msg;
import io.github.malonetalk.model.bo.ChatStreamEvent;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.TurnItem;
import java.util.List;

/** 在响应阶段按当前权限加载图表展示数据，不改写持久化会话中的结果引用。 */
public interface SessionChartService {
    /** 为实时图表工具事件加载已授权的数据；保留其他事件，单个图表不可用时降级展示。 */
    ChatStreamEvent hydrate(ChatStreamEvent event, List<Msg> messages, ToolCallContext context);

    /** 为历史回放的图表加载当前可访问的数据；保留其他文本与轨迹，取消信号继续向上传递。 */
    List<TurnItem> hydrate(List<TurnItem> turns, List<Msg> messages, ToolCallContext context);
}
