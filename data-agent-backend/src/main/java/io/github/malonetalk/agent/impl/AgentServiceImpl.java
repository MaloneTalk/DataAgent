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

import io.agentscope.core.ReActAgent;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.session.Session;
import io.github.malonetalk.agent.AgentFactory;
import io.github.malonetalk.agent.AgentService;
import io.github.malonetalk.agent.ChatTurnPreparationService;
import io.github.malonetalk.agent.tools.AgentToolRuntime;
import io.github.malonetalk.enums.ChatStreamEventType;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorResponse;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.exception.ExceptionResponseMapper;
import io.github.malonetalk.helper.session.SessionEventHelper;
import io.github.malonetalk.model.bo.AccessScope;
import io.github.malonetalk.model.bo.ChatCommandBo;
import io.github.malonetalk.model.bo.ChatStreamEvent;
import io.github.malonetalk.model.bo.PreparedChatTurnBo;
import io.github.malonetalk.model.bo.SecondFactorResumeBo;
import io.github.malonetalk.model.bo.ToolResultBo;
import io.github.malonetalk.service.model.ModelConfigService;
import io.github.malonetalk.service.permission.SessionOwnershipService;
import io.github.malonetalk.service.provenance.AnswerProvenanceService;
import io.github.malonetalk.service.session.SessionChartService;
import io.github.malonetalk.service.session.SessionService;
import io.github.malonetalk.spi.ChatExecutionPort;
import io.github.malonetalk.spi.ChatExecutionPort.Execution;
import io.github.malonetalk.spi.ExecutionHandle;
import io.github.malonetalk.spi.model.ModelConfigBo;
import io.github.malonetalk.utils.LogValueUtils;
import io.opentelemetry.context.Context;
import io.opentelemetry.instrumentation.reactor.v3_1.ContextPropagationOperator;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.SignalType;
import reactor.core.scheduler.Schedulers;

/** 协调流式对话的执行、取消和结束保存；授权准备及 Agent 装配由独立能力负责。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AgentServiceImpl implements AgentService {
    private final SessionService sessionService;
    private final SessionOwnershipService ownership;
    private final ExceptionResponseMapper exceptionResponseMapper;
    private final SessionEventHelper eventConverter;
    private final AnswerProvenanceService answerProvenanceService;
    private final ChatExecutionPort chatExecutions;
    private final ChatTurnPreparationService turnPreparation;
    private final AgentFactory agentFactory;
    private final SessionChartService charts;
    private final ModelConfigService modelConfigService;
    private final AgentToolRuntime toolRuntime;

    @Override
    public void cancel(int userId, String sessionId, String executionId) {
        ownership.requireOwnership(AccessScope.ownedBy(userId), sessionId);
        chatExecutions.cancel(sessionId, executionId);
    }

    @Override
    public Flux<ChatStreamEvent> chatStream(ChatCommandBo command) {
        ownership.requireOwnership(AccessScope.ownedBy(command.userId()), command.sessionId());
        // 流开始前同步解析会话绑定的模型；无可用模型直接映射为 HTTP 错误，不能落入 SSE。
        ModelConfigBo modelConfig =
                modelConfigService.requireUsableConfig(
                        command.userId(),
                        sessionService.getSessionModelConfigId(command.sessionId()));
        Context otelContext = Context.current();
        return Flux.defer(() -> loggedStream(command, modelConfig))
                .contextWrite(
                        ctx ->
                                ContextPropagationOperator.storeOpenTelemetryContext(
                                        ctx, otelContext))
                .concatWithValues(
                        ChatStreamEvent.builder()
                                .type(ChatStreamEventType.DONE)
                                .isLast(true)
                                .build());
    }

    /** 每次订阅独立计时；结束确认完成后记录结果，错误映射前保留真实失败状态。 */
    private Flux<ChatStreamEvent> loggedStream(ChatCommandBo command, ModelConfigBo modelConfig) {
        long startedAt = System.nanoTime();
        var cancelled = new AtomicBoolean();
        return Flux.usingWhen(
                        Mono.fromSupplier(
                                () ->
                                        chatExecutions.start(
                                                command.sessionId(), command.executionId())),
                        execution ->
                                Flux.defer(() -> streamAgent(command, execution, modelConfig))
                                        .takeUntilOther(
                                                execution
                                                        .cancellation()
                                                        .doOnSuccess(
                                                                ignored -> cancelled.set(true)))
                                        .doOnCancel(execution::cancel),
                        Execution::finish,
                        (execution, error) -> execution.finish(),
                        execution ->
                                Mono.defer(execution::finish)
                                        .onErrorResume(
                                                error -> {
                                                    exceptionResponseMapper.logMapped(
                                                            log,
                                                            error,
                                                            exceptionResponseMapper.resolve(error),
                                                            chatLogContext(command)
                                                                    + " phase=cancel_cleanup"
                                                                    + " durationMs="
                                                                    + (System.nanoTime()
                                                                                    - startedAt)
                                                                            / 1_000_000);
                                                    // 下游已取消，清理失败在此处终结，避免仅落入 onErrorDropped。
                                                    return Mono.empty();
                                                }))
                .doOnComplete(
                        () ->
                                log.info(
                                        "{} outcome={} durationMs={}",
                                        chatLogContext(command),
                                        cancelled.get() ? "cancelled" : "completed",
                                        (System.nanoTime() - startedAt) / 1_000_000))
                // 连接关闭仅表示请求取消，不能宣称底层查询已完成退出确认。
                .doOnCancel(
                        () ->
                                log.info(
                                        "{} outcome=cancel_requested durationMs={}",
                                        chatLogContext(command),
                                        (System.nanoTime() - startedAt) / 1_000_000))
                .onErrorResume(
                        error ->
                                toErrorEvent(
                                        error,
                                        chatLogContext(command)
                                                + " durationMs="
                                                + (System.nanoTime() - startedAt) / 1_000_000));
    }

    /** 仅记录调用身份和执行标识，不包含对话文本或工具参数。 */
    private String chatLogContext(ChatCommandBo command) {
        return "operation=chat.stream userId=%s sessionId=%s executionId=%s"
                .formatted(
                        command.userId(),
                        LogValueUtils.identifier(command.sessionId()),
                        LogValueUtils.identifier(command.executionId()));
    }

    private Flux<ChatStreamEvent> streamAgent(
            ChatCommandBo command, ExecutionHandle execution, ModelConfigBo modelConfig) {
        PreparedChatTurnBo turn = turnPreparation.prepare(command, execution);
        var eventStream = new AgentEventStream();
        ReActAgent agent = agentFactory.create(turn.context(), eventStream, modelConfig);
        Session session = sessionService.getSession();
        String sessionId = turn.context().sessionId();
        agent.loadIfExists(session, sessionId);
        List<ChatStreamEvent> provenanceEvents = new ArrayList<>();
        Msg inputMessage = turn.message();
        if (turn.secondFactorResume().isPresent()) {
            inputMessage = resumeSecondFactorTool(agent, turn);
        }

        // Agent 调用保留在取消链中；trace context 由 chatStream 统一传入 Reactor。
        return eventStream.stream(agent, inputMessage)
                .subscribeOn(Schedulers.boundedElastic())
                .flatMapIterable(eventConverter::map)
                .doOnNext(
                        event -> {
                            if (event.toolCall() != null || event.toolResult() != null)
                                provenanceEvents.add(event);
                        })
                // 先收集轻量证据，再补齐仅供 SSE 展示的图表行；完整数据不进入持久化输入。
                .map(
                        event ->
                                charts.hydrate(
                                        event, agent.getMemory().getMessages(), turn.context()))
                .doOnComplete(
                        () ->
                                saveProvenance(
                                        sessionId,
                                        turn.context().userId(),
                                        turn.answerId(),
                                        provenanceEvents,
                                        "COMPLETE"))
                .doFinally(signal -> finishTurn(agent, session, turn, provenanceEvents, signal));
    }

    /** 使用原工具入参重新执行挂起工具，并把真实结果作为原 toolCallId 的结果继续同一轮对话。 */
    private Msg resumeSecondFactorTool(ReActAgent agent, PreparedChatTurnBo turn) {
        SecondFactorResumeBo resume = turn.secondFactorResume().orElseThrow();
        ToolResultBo result =
                toolRuntime.invoke(
                        resume.toolName(), resume.input(), turn.context(), agent.getMemory());
        ToolResultBlock block =
                new ToolResultBlock(
                        resume.toolCallId(),
                        resume.toolName(),
                        List.of(TextBlock.builder().text(result.text()).build()),
                        result.metadata());
        return Msg.builder().role(MsgRole.TOOL).content(block).build();
    }

    /** 中断同样保存记忆和部分证据；记忆保存失败不能跳过部分证据的收尾。 */
    private void finishTurn(
            ReActAgent agent,
            Session session,
            PreparedChatTurnBo turn,
            List<ChatStreamEvent> events,
            SignalType signal) {
        String sessionId = turn.context().sessionId();
        try {
            saveSession(agent, session, sessionId, turn.userText());
        } catch (RuntimeException error) {
            exceptionResponseMapper.logMapped(
                    log,
                    error,
                    BusinessErrorBuilder.forType(ErrorType.OPERATION_FAILED).build(),
                    "operation=chat.save_session sessionId=" + LogValueUtils.identifier(sessionId));
        } finally {
            if (signal != SignalType.ON_COMPLETE)
                saveProvenance(
                        sessionId, turn.context().userId(), turn.answerId(), events, "PARTIAL");
        }
    }

    private void saveSession(
            ReActAgent agent, Session session, String sessionId, Optional<String> userInput) {
        agent.saveTo(session, sessionId);
        sessionService.recordActivity(sessionId, userInput);
    }

    private void saveProvenance(
            String sessionId,
            int userId,
            String answerId,
            List<ChatStreamEvent> events,
            String status) {
        try {
            answerProvenanceService.save(sessionId, userId, answerId, events, status);
        } catch (RuntimeException e) {
            exceptionResponseMapper.logMapped(
                    log,
                    e,
                    BusinessErrorBuilder.forType(ErrorType.OPERATION_FAILED).build(),
                    "operation=chat.save_provenance sessionId=%s answerId=%s"
                            .formatted(
                                    LogValueUtils.identifier(sessionId),
                                    LogValueUtils.identifier(answerId)));
        }
    }

    private Flux<ChatStreamEvent> toErrorEvent(Throwable exception, String context) {
        ErrorResponse errorResponse = exceptionResponseMapper.resolve(exception);
        exceptionResponseMapper.logMapped(log, exception, errorResponse, context);
        return Flux.just(
                ChatStreamEvent.builder()
                        .type(ChatStreamEventType.ERROR)
                        .isLast(true)
                        .content(errorResponse.message())
                        .code(errorResponse.code())
                        .errorCode(errorResponse.errorCode().name())
                        .message(errorResponse.message())
                        .hint(errorResponse.hint())
                        .build());
    }
}
