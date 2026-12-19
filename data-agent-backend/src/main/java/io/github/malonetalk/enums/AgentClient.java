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
package io.github.malonetalk.enums;

import java.util.Locale;

/** 调用外部 Agent 接口的客户端类型，用于选择客户端特定的工具展示与指南内容。 */
public enum AgentClient {
    CLI,
    DSH;

    private static final String DSH_PRODUCT = "data-agent-dsh/";

    /** 根据 User-Agent 的 product token 识别客户端；缺失或未知客户端按 CLI 兼容处理。 */
    public static AgentClient fromUserAgent(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) {
            return CLI;
        }
        String normalized = userAgent.toLowerCase(Locale.ROOT);
        return normalized.contains(DSH_PRODUCT) ? DSH : CLI;
    }
}
