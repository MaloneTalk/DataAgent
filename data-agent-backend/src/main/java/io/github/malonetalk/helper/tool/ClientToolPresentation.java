/*
 * Copyright (C) 2026 github.com/MaloneTalk
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or any later version.
 *
 * This program is distributed in the hope that it will be useful
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 * limitations under the License.
 */
package io.github.malonetalk.helper.tool;

import io.github.malonetalk.enums.AgentClient;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 按外部客户端类型调整工具名称与描述引用的无状态规则。 */
public final class ClientToolPresentation {
    public static final String CONFIRM_METRIC_TOOL = "dataagent_confirm_metric_choice";
    public static final String EXPORT_RESULT_TOOL = "dataagent_export_result";

    private static final String TOOL_PREFIX = "dataagent_";
    private static final String MAINTENANCE_PREFIX = "dataagent_maintenance_";
    private static final Pattern INVALID_NAME_CHARS = Pattern.compile("[^A-Za-z0-9_-]");

    private ClientToolPresentation() {}

    /** 返回客户端用于模型展示的工具名；CLI 不区分展示名时返回 null。 */
    public static String toolClientName(AgentClient client, String name) {
        return client == AgentClient.DSH ? TOOL_PREFIX + sanitize(name) : null;
    }

    /** 返回客户端用于模型展示的维护操作工具名；CLI 不区分展示名时返回 null。 */
    public static String operationClientName(AgentClient client, String name) {
        return client == AgentClient.DSH ? MAINTENANCE_PREFIX + sanitize(name) : null;
    }

    /** 将描述中引用的工具名和 CLI 操作写法替换为当前客户端可调用的名称。 */
    public static String adaptDescription(
            AgentClient client,
            String description,
            Collection<String> toolNames,
            Collection<String> operationNames) {
        if (client != AgentClient.DSH || description == null || description.isEmpty()) {
            return description;
        }
        Map<String, String> replacements = new LinkedHashMap<>();
        for (String name : toolNames) {
            String mapped = toolClientName(client, name);
            if (mapped != null) {
                replacements.put(name, mapped);
            }
        }
        for (String name : operationNames) {
            String mapped = operationClientName(client, name);
            if (mapped != null) {
                replacements.put(name, mapped);
            }
        }
        replacements.put("data-agent-cli export-result", EXPORT_RESULT_TOOL);
        replacements.put("ask_user", "ask_user_question");
        replacements.put("tools confirm-metric <metric-key>", CONFIRM_METRIC_TOOL);

        String result = description;
        List<String> names =
                replacements.keySet().stream()
                        .sorted(Comparator.comparingInt(String::length).reversed())
                        .toList();
        for (String name : names) {
            String replacement = replacements.get(name);
            if (name.equals(replacement)) {
                continue;
            }
            Pattern pattern =
                    Pattern.compile(
                            "(?<![A-Za-z0-9_])"
                                    + Pattern.quote(name)
                                    + "(?![A-Za-z0-9_])");
            result = pattern.matcher(result).replaceAll(Matcher.quoteReplacement(replacement));
        }
        return result;
    }

    private static String sanitize(String name) {
        String sanitized = INVALID_NAME_CHARS.matcher(name).replaceAll("_");
        sanitized = sanitized.replaceAll("^_+|_+$", "");
        return sanitized.isEmpty() ? "tool" : sanitized;
    }
}
