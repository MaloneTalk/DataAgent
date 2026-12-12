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
package io.github.malonetalk.service.tool;

import io.github.malonetalk.model.bo.ToolCallContext;
import java.util.Map;

/** 工具风险控制业务契约；实现与事务边界位于 impl 包。 */
public interface ToolRiskService {

    /** 按工具类型、参数及调用上下文检查风险和功能权限。 */
    void requireAllowed(ToolCallContext context, String toolName, Map<String, Object> input);
}
