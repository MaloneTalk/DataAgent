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
package io.github.malonetalk.model.converter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.message.Msg;
import io.github.malonetalk.model.bo.SessionDebugMessageBo;
import io.github.malonetalk.model.vo.SessionDebugMessageVo;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 将 SDK 消息映射为项目诊断模型；扩展内容保留 JSON 形态以兼容历史数据。 */
@Component
@RequiredArgsConstructor
public class SessionDebugConverter {
    private final ObjectMapper mapper;

    /** 只复制诊断字段；内容块与 metadata 保留扩展 JSON，不向上层暴露 SDK 类型。 */
    public SessionDebugMessageBo toBo(Msg message) {
        return SessionDebugMessageBo.builder()
                .id(message.getId())
                .name(message.getName())
                .role(message.getRole().name())
                .content(
                        message.getContent().stream()
                                .map(block -> mapper.<JsonNode>valueToTree(block))
                                .toList())
                .metadata(mapper.valueToTree(message.getMetadata()))
                .timestamp(message.getTimestamp())
                .build();
    }

    public SessionDebugMessageVo toVo(SessionDebugMessageBo message) {
        return SessionDebugMessageVo.builder()
                .id(message.id())
                .name(message.name())
                .role(message.role())
                .content(message.content())
                .metadata(message.metadata())
                .timestamp(message.timestamp())
                .build();
    }
}
