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
package io.github.malonetalk.agent.impl;

import io.agentscope.core.message.ContentBlock;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.message.ToolUseBlock;
import io.github.malonetalk.agent.ChatTurnPreparationService;
import io.github.malonetalk.common.ToolCallConstants;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.infrastructure.execution.ChatExecutionRegistry.Execution;
import io.github.malonetalk.model.bo.AccessScope;
import io.github.malonetalk.model.bo.ChatCommandBo;
import io.github.malonetalk.model.bo.PreparedChatTurnBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.dto.ChatRequest;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.service.datasource.DatasourceQueryService;
import io.github.malonetalk.service.metric.MetricClarificationService;
import io.github.malonetalk.service.permission.DataPermissionService;
import io.github.malonetalk.service.permission.PermissionService;
import io.github.malonetalk.service.session.SessionDatasourceService;
import io.github.malonetalk.service.session.SessionOwnershipService;
import io.github.malonetalk.service.session.SessionService;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** 准备已授权的一轮对话；续接沿用已保存的数据源范围，不能借工具回复切换范围。 */
@Service
@RequiredArgsConstructor
public class ChatTurnPreparationServiceImpl implements ChatTurnPreparationService {
    private final SessionService sessionService;
    private final SessionOwnershipService ownership;
    private final SessionDatasourceService sessionDatasourceService;
    private final DatasourceQueryService datasourceService;
    private final PermissionService permissions;
    private final DataPermissionService dataPermissions;
    private final MetricClarificationService metricClarification;

    @Override
    public PreparedChatTurnBo prepare(ChatCommandBo command, Execution execution) {
        var user = permissions.require(command.userId(), PermissionEnum.ANALYSIS_CHAT_USE);
        ownership.requireOwnership(AccessScope.ownedBy(command.userId()), command.sessionId());
        List<ChatRequest.ToolResultInput> replies =
                Optional.ofNullable(command.toolResults()).orElseGet(List::of);
        boolean resuming = !replies.isEmpty();
        ToolCallContext context =
                ToolCallContext.builder()
                        .sessionId(command.sessionId())
                        .userId(command.userId())
                        .datasourceIds(bindDatasources(command, user, resuming))
                        .execution(Optional.of(execution))
                        .build();
        validateClientToolResults(command.userId(), command.sessionId(), replies);
        if (resuming) replies = acceptUserReplies(context, replies);
        Optional<String> userText =
                resuming ? Optional.empty() : Optional.ofNullable(command.message());
        Msg message = buildUserMessage(userText, replies);
        String answerId =
                resuming
                        ? sessionService
                                .getLatestUserMessageId(command.sessionId())
                                .orElse(message.getId())
                        : message.getId();
        return new PreparedChatTurnBo(context, message, answerId, userText);
    }

    /** 普通提问替换绑定；续接只重新授权已有绑定，空绑定按资源不可用处理。 */
    private List<Integer> bindDatasources(
            ChatCommandBo command, UserContextBo user, boolean resuming) {
        List<Integer> requested =
                resuming
                        ? sessionDatasourceService.findDatasourceIds(command.sessionId())
                        : Optional.ofNullable(command.datasourceIds()).orElseGet(List::of);
        if (resuming && requested.isEmpty())
            throw BusinessErrorBuilder.forType(ErrorType.BOUND_DATASOURCE_UNAVAILABLE)
                    .toException();
        List<Integer> allowed = resolveDatasourceIds(user, requested);
        if (!resuming)
            sessionDatasourceService.replaceSessionDatasources(command.sessionId(), allowed, user);
        return allowed;
    }

    /** 将已验证的澄清回复转换为当前指标口径，无需改写的回复保留原值。 */
    private List<ChatRequest.ToolResultInput> acceptUserReplies(
            ToolCallContext context, List<ChatRequest.ToolResultInput> results) {
        return results.stream()
                .map(
                        result ->
                                metricClarification
                                        .acceptUserReply(
                                                context, result.toolCallId(), result.output())
                                        .map(
                                                output ->
                                                        new ChatRequest.ToolResultInput(
                                                                result.toolCallId(),
                                                                result.toolName(),
                                                                output))
                                        .orElse(result))
                .toList();
    }

    private List<Integer> resolveDatasourceIds(
            UserContextBo user, List<Integer> requestedDatasourceIds) {
        Set<Integer> accessible = dataPermissions.accessibleDatasourceIds(user);
        List<Integer> requested =
                requestedDatasourceIds.stream().filter(Objects::nonNull).distinct().toList();

        if (requested.isEmpty()) {
            if (accessible.isEmpty()) {
                throw BusinessErrorBuilder.forType(ErrorType.FORBIDDEN)
                        .message("No accessible datasource.")
                        .toException();
            }
            return accessible.stream().sorted().toList();
        }

        Set<Integer> activeIds =
                datasourceService.findActiveByIds(requested).stream()
                        .map(DatasourcePo::getId)
                        .collect(Collectors.toSet());
        for (Integer datasourceId : requested) {
            if (!activeIds.contains(datasourceId)) {
                throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                        .message("Datasource unavailable: " + datasourceId)
                        .toException();
            }
            if (!accessible.contains(datasourceId)) {
                throw BusinessErrorBuilder.forType(ErrorType.FORBIDDEN)
                        .message("Datasource access denied: " + datasourceId)
                        .toException();
            }
        }
        return requested;
    }

    private void validateClientToolResults(
            int userId, String sessionId, List<ChatRequest.ToolResultInput> toolResults) {
        if (toolResults.isEmpty()) return;
        var pending =
                sessionService.getSessionDebug(sessionId, AccessScope.ownedBy(userId)).stream()
                        .flatMap(msg -> msg.getContent().stream())
                        .filter(block -> block instanceof ToolUseBlock)
                        .map(block -> (ToolUseBlock) block)
                        .filter(block -> ToolCallConstants.ASK_USER.equals(block.getName()))
                        .map(ToolUseBlock::getId)
                        .collect(Collectors.toSet());
        if (toolResults.stream()
                .anyMatch(
                        result ->
                                !ToolCallConstants.ASK_USER.equals(result.toolName())
                                        || !pending.contains(result.toolCallId()))) {
            throw BusinessErrorBuilder.forType(ErrorType.FORBIDDEN).toException();
        }
    }

    private Msg buildUserMessage(
            Optional<String> userInput, List<ChatRequest.ToolResultInput> toolResults) {
        if (toolResults.isEmpty()) {
            return Msg.builder().textContent(userInput.orElse("")).build();
        }
        List<ContentBlock> blocks =
                toolResults.stream().<ContentBlock>map(this::toToolResultBlock).toList();
        return Msg.builder().role(MsgRole.TOOL).content(blocks).build();
    }

    private ToolResultBlock toToolResultBlock(ChatRequest.ToolResultInput toolResult) {
        return ToolResultBlock.builder()
                .id(toolResult.toolCallId())
                .name(toolResult.toolName())
                .output(TextBlock.builder().text(toolResult.output()).build())
                .build();
    }
}
