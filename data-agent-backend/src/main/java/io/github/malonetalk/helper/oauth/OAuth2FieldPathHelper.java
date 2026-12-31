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
package io.github.malonetalk.helper.oauth;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.List;

/** OAuth2 配置中的多值列表拆分和 userinfo 点路径取值规则；不访问网络或持久层。 */
public final class OAuth2FieldPathHelper {

    private OAuth2FieldPathHelper() {}

    /** 使用逗号或空白拆分多值配置，忽略空项并保持顺序。 */
    public static List<String> splitValues(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        for (String part : value.split("[,，\\s]+")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                result.add(trimmed);
            }
        }
        return result;
    }

    /** 按顺序返回第一个解析出的非空文本；支持 {@code data.open_id} 和数组下标路径。 */
    public static String firstText(JsonNode root, String fieldPaths) {
        if (root == null) {
            return "";
        }
        for (String path : splitValues(fieldPaths)) {
            String text = textAtPath(root, path);
            if (!text.isBlank()) {
                return text;
            }
        }
        return "";
    }

    /** 解析单个点路径；非标量节点或缺失字段返回空字符串。 */
    public static String textAtPath(JsonNode root, String path) {
        if (root == null || path == null || path.isBlank()) {
            return "";
        }
        String normalized = path.trim();
        if (normalized.startsWith("$.")) {
            normalized = normalized.substring(2);
        }
        JsonNode current = root;
        for (String part : normalized.split("\\.")) {
            if (current == null || part.isBlank()) {
                return "";
            }
            if (current.isArray() && part.matches("\\d+")) {
                current = current.get(Integer.parseInt(part));
            } else {
                current = current.get(part);
            }
        }
        if (current == null || current.isNull()) {
            return "";
        }
        String text = current.isValueNode() ? current.asText() : current.toString();
        return text == null ? "" : text.trim();
    }
}
