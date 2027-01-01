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
package io.github.malonetalk.controller;

import io.github.malonetalk.agent.AgentService;
import io.github.malonetalk.annotation.RequirePermission;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.model.bo.ChatCommandBo;
import io.github.malonetalk.model.bo.ChatStreamEvent;
import io.github.malonetalk.model.dto.ChatRequest;
import io.github.malonetalk.model.holder.UserContextHolder;
import io.github.malonetalk.model.vo.BooleanVo;
import io.github.malonetalk.service.permission.SecondFactorService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

/** 对话流与取消入口；在请求线程捕获身份，业务校验由 AgentService 完成。 */
@RestController
@Validated
@RequiredArgsConstructor
@RequestMapping("/api/agent")
public class AgentController {
    private final AgentService agentService;
    private final UserContextHolder users;

    @PostMapping("/session/{sessionId}/cancel")
    @RequirePermission(PermissionEnum.ANALYSIS_CHAT_USE)
    public BooleanVo cancel(
            @PathVariable String sessionId,
            @RequestParam @NotBlank @Size(max = 64) String executionId) {
        agentService.cancel(users.checkAndGet().userId(), sessionId, executionId);
        return BooleanVo.TRUE;
    }

    @PostMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @RequirePermission(PermissionEnum.ANALYSIS_CHAT_USE)
    public Flux<ServerSentEvent<ChatStreamEvent>> chatStream(
            @Valid @RequestBody ChatRequest request,
            @RequestHeader(value = SecondFactorService.STEP_UP_HEADER, required = false)
                    String stepUpToken) {
        // Capture the authenticated identity before Reactor switches threads.
        var resume = request.secondFactorResume();
        var command =
                ChatCommandBo.builder()
                        .userId(users.checkAndGet().userId())
                        .sessionId(request.sessionId())
                        .message(request.message())
                        .toolResults(request.toolResults())
                        .datasourceIds(request.datasourceIds())
                        .executionId(Optional.ofNullable(request.executionId()))
                        .stepUpToken(Optional.ofNullable(stepUpToken))
                        .resumeToolCallId(resume == null ? null : resume.toolCallId())
                        .resumeToolName(resume == null ? null : resume.toolName())
                        .build();
        return agentService
                .chatStream(command)
                .map(
                        event ->
                                ServerSentEvent.<ChatStreamEvent>builder()
                                        .event(event.type().getCode())
                                        .data(event)
                                        .build());
    }
}
