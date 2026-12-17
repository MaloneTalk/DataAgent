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
package io.github.malonetalk.spi.cli;

import io.github.malonetalk.model.bo.ToolCallContext;
import java.util.Map;

/** CLI 工具调用使用的风险检查端口，隔离基础设施适配与 Service 实现。 */
public interface ToolRiskPort {
    /** 工具调用的风险规则扩展入口，接收身份上下文、工具名和参数。 */
    void requireAllowed(ToolCallContext context, String toolName, Map<String, Object> input);
}
