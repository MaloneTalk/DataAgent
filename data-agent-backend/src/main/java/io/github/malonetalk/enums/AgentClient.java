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
package io.github.malonetalk.enums;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 调用外部 Agent 接口的客户端类型，用于选择客户端特定的工具展示与指南内容。 */
public enum AgentClient {
    CLI("data-agent-cli"),
    DSH("data-agent-dsh");

    private final Pattern productPattern;

    AgentClient(String product) {
        this.productPattern =
                Pattern.compile("(?i)(?:^|\\s)" + Pattern.quote(product) + "/([^\\s]+)");
    }

    /** 根据 User-Agent 的 product token 识别客户端；缺少 DSH token 时按 CLI 兼容处理。 */
    public static AgentClient fromUserAgent(String userAgent) {
        return declaresDsh(userAgent) ? DSH : CLI;
    }

    /** 判断 User-Agent 是否声明了 DSH 客户端 product token（即使版本段格式非法）。 */
    private static boolean declaresDsh(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) {
            return false;
        }
        return userAgent.toLowerCase(Locale.ROOT).contains("data-agent-dsh/");
    }

    /** 从 User-Agent 中提取当前客户端类型的版本；缺少对应 product token 时返回 empty。 */
    public Optional<String> version(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) {
            return Optional.empty();
        }
        Matcher matcher = productPattern.matcher(userAgent.trim());
        if (!matcher.find()) {
            return Optional.empty();
        }
        String version = matcher.group(1).trim();
        return version.isEmpty() ? Optional.empty() : Optional.of(version);
    }
}
