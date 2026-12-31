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
package io.github.malonetalk.model.bo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.malonetalk.enums.ChatStreamEventType;
import java.util.Map;
import lombok.Builder;

/**
 * 对话流的统一事件；错误事件同时保留原 content/errorCode 字段和完整错误契约。
 *
 * @param code 错误对应的数值状态码，非错误事件为空
 * @param message 错误原因，与错误事件的 content 一致以兼容已有客户端
 * @param hint 失败后的处理建议，非错误事件为空
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@Builder(toBuilder = true)
public record ChatStreamEvent(
        ChatStreamEventType type,
        String messageId,
        boolean isLast,
        String content,
        ToolCallInfo toolCall,
        ToolResultInfo toolResult,
        String errorCode,
        Integer code,
        String message,
        String hint) {

    public record ToolCallInfo(String id, String name, Map<String, Object> input) {}

    public record ToolResultInfo(
            String id,
            String name,
            String output,
            boolean suspended,
            @JsonIgnore Map<String, Object> metadata) {

        public ToolResultInfo(String id, String name, String output, boolean suspended) {
            this(id, name, output, suspended, Map.of());
        }

        @JsonProperty("chart")
        @JsonInclude(JsonInclude.Include.NON_NULL)
        public Object chart() {
            return metadata.get(ChartPayloadBo.METADATA_KEY);
        }

        @JsonProperty("downloadUrl")
        @JsonInclude(JsonInclude.Include.NON_NULL)
        public String downloadUrl() {
            return metadata.get("downloadUrl") instanceof String url ? url : null;
        }
    }
}
