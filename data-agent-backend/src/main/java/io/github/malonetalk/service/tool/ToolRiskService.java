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
package io.github.malonetalk.service.tool;

import io.github.malonetalk.model.bo.ToolCallContext;
import java.util.Map;

/** 工具风险控制业务契约；实现与事务边界位于 impl 包。 */
public interface ToolRiskService {

    /** 工具调用的风险规则扩展入口，接收身份上下文、工具名和参数；当前实现允许全部调用，功能权限由调用入口另行校验。 */
    void requireAllowed(ToolCallContext context, String toolName, Map<String, Object> input);
}
