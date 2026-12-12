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
import io.github.malonetalk.model.bo.ToolCallContext;
import java.util.List;

/** 报告引用内容业务契约；实现与事务边界位于 impl 包。 */
public interface ReportContentService {

    /** 解析报告中的图表和结果引用，重新授权并替换为可信内容。 */
    String resolve(String markdown, List<Msg> messages, ToolCallContext context);
}
