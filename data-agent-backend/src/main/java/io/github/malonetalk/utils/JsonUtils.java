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
package io.github.malonetalk.utils;

import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/** 复用应用配置的 Jackson 映射器处理 JSON，并统一转换异常为内部错误。 */
@Component
@AllArgsConstructor
public class JsonUtils {
    private final ObjectMapper objectMapper;

    /** 将对象序列化为 JSON；null 输出 JSON 的 null 字面量，失败时抛出 INTERNAL_ERROR。 */
    public String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            throw BusinessErrorBuilder.forType(ErrorType.INTERNAL_ERROR)
                    .message("json serialize exception.")
                    .cause(e)
                    .toException();
        }
    }

    /**
     * 按包含泛型信息的目标类型反序列化 JSON；JSON 的 null 字面量可返回 null。
     * 输入或类型引用为 null、格式非法或映射失败时，统一抛出 INTERNAL_ERROR。
     */
    public <T> T toObj(String json, TypeReference<T> ref) {
        try {
            return objectMapper.readValue(json, ref);
        } catch (Exception e) {
            throw BusinessErrorBuilder.forType(ErrorType.INTERNAL_ERROR)
                    .message("json deserialize exception.")
                    .cause(e)
                    .toException();
        }
    }
}
