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
package io.github.malonetalk.agent.impl;

import io.agentscope.core.message.ContentBlock;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.message.ToolUseBlock;
import io.github.malonetalk.agent.ChatTurnPreparationService;
import io.github.malonetalk.annotation.RequirePermission;
import io.github.malonetalk.common.ToolCallConstants;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.helper.tool.ToolExceptionMapper;
import io.github.malonetalk.model.bo.AccessScope;
import io.github.malonetalk.model.bo.ChatCommandBo;
import io.github.malonetalk.model.bo.PreparedChatTurnBo;
import io.github.malonetalk.model.bo.SecondFactorResumeBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.converter.ChatMessageConverter;
import io.github.malonetalk.model.dto.ChatRequest;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.service.datasource.DatasourceQueryService;
import io.github.malonetalk.service.metric.MetricClarificationService;
import io.github.malonetalk.service.permission.DataPermissionService;
import io.github.malonetalk.service.permission.PermissionService;
import io.github.malonetalk.service.permission.SessionOwnershipService;
import io.github.malonetalk.service.session.SessionDatasourceService;
import io.github.malonetalk.service.session.SessionService;
import io.github.malonetalk.spi.ExecutionHandle;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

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
    private final ChatMessageConverter messages;

    @Override
    @RequirePermission(value = PermissionEnum.ANALYSIS_CHAT_USE, userId = "#command.userId()")
    public PreparedChatTurnBo prepare(ChatCommandBo command, ExecutionHandle execution) {
        var user = permissions.user(command.userId());
        ownership.requireOwnership(AccessScope.ownedBy(command.userId()), command.sessionId());
        List<ChatRequest.ToolResultInput> replies =
                Optional.ofNullable(command.toolResults()).orElseGet(List::of);
        boolean hasSecondFactorResume = StringUtils.hasText(command.resumeToolCallId());
        if (hasSecondFactorResume && !replies.isEmpty()) {
            throw BusinessErrorBuilder.forType(ErrorType.FORBIDDEN).toException();
        }
        boolean resuming = !replies.isEmpty() || hasSecondFactorResume;
        ToolCallContext context =
                ToolCallContext.builder()
                        .sessionId(command.sessionId())
                        .userId(command.userId())
                        .datasourceIds(bindDatasources(command, user, resuming))
                        .execution(Optional.of(execution))
                        .stepUpToken(command.stepUpToken())
                        .suspendOnSecondFactor(true)
                        .build();
        validateClientToolResults(command.userId(), command.sessionId(), replies);
        Optional<SecondFactorResumeBo> secondFactorResume =
                hasSecondFactorResume
                        ? Optional.of(validateSecondFactorResume(command))
                        : Optional.empty();
        if (!replies.isEmpty()) replies = acceptUserReplies(context, replies);
        Optional<String> userText =
                resuming ? Optional.empty() : Optional.ofNullable(command.message());
        Msg message = messages.toInputMessage(userText, replies);
        String answerId =
                resuming
                        ? sessionService
                                .getLatestUserMessageId(command.sessionId())
                                .orElse(message.getId())
                        : message.getId();
        return new PreparedChatTurnBo(context, message, answerId, userText, secondFactorResume);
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
                throw BusinessErrorBuilder.forType(ErrorType.BOUND_DATASOURCE_UNAVAILABLE)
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

    /** 只允许恢复当前会话中真实挂起且带二次验证标记的敏感工具调用；原入参取自服务端会话。 */
    private SecondFactorResumeBo validateSecondFactorResume(ChatCommandBo command) {
        Integer userId = command.userId();
        String sessionId = command.sessionId();
        String toolCallId = command.resumeToolCallId();
        String toolName = command.resumeToolName();
        if (!StringUtils.hasText(toolName)) {
            throw BusinessErrorBuilder.forType(ErrorType.FORBIDDEN).toException();
        }
        ToolUseBlock pendingUse = null;
        Set<String> resultIds = new HashSet<>();
        Map<String, Boolean> suspendedMarkers = new HashMap<>();
        var messages = sessionService.getSessionDebug(sessionId, AccessScope.ownedBy(userId));
        for (Msg msg : messages) {
            for (ContentBlock block : msg.getContent()) {
                if (block instanceof ToolUseBlock use
                        && toolCallId.equals(use.getId())
                        && toolName.equals(use.getName())) {
                    pendingUse = use;
                }
                if (block instanceof ToolResultBlock result) {
                    resultIds.add(result.getId());
                    if (result.isSuspended() && isSecondFactorSuspended(result)) {
                        suspendedMarkers.put(result.getId(), true);
                    }
                }
            }
        }
        if (pendingUse == null
                || (resultIds.contains(toolCallId) && !suspendedMarkers.containsKey(toolCallId))) {
            throw BusinessErrorBuilder.forType(ErrorType.FORBIDDEN).toException();
        }
        Map<String, Object> input = pendingUse.getInput();
        return new SecondFactorResumeBo(
                toolCallId, toolName, command.stepUpToken(), input == null ? Map.of() : input);
    }

    private static boolean isSecondFactorSuspended(ToolResultBlock result) {
        String text =
                result.getOutput().stream()
                        .filter(TextBlock.class::isInstance)
                        .map(block -> ((TextBlock) block).getText())
                        .collect(Collectors.joining());
        return text.startsWith(ToolExceptionMapper.SECOND_FACTOR_SUSPEND_PREFIX);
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
}
