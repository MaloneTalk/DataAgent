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
import io.github.malonetalk.model.bo.ToolCallContext;
import java.util.List;

/** 报告引用内容业务契约；实现与事务边界位于 impl 包。 */
public interface ReportContentService {

    /**
     * 将正文中的图表和结果占位符解析为当前会话中已重新授权的图表或表格，并追加来源追溯信息。
     * 拒绝裸图表配置、格式错误或缺少有效引用的正文；内联结果表最多 200 行，messages 用于兼容旧会话引用。
     */
    String resolve(String markdown, List<Msg> messages, ToolCallContext context);
}
