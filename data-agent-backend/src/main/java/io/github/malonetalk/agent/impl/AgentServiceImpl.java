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

import io.agentscope.core.ReActAgent;
import io.agentscope.core.session.Session;
import io.github.malonetalk.agent.AgentFactory;
import io.github.malonetalk.agent.AgentService;
import io.github.malonetalk.agent.ChatTurnPreparationService;
import io.github.malonetalk.enums.ChatStreamEventType;
import io.github.malonetalk.exception.ErrorResponse;
import io.github.malonetalk.exception.ExceptionResponseMapper;
import io.github.malonetalk.helper.session.SessionEventHelper;
import io.github.malonetalk.infrastructure.execution.ChatExecutionRegistry;
import io.github.malonetalk.infrastructure.execution.ChatExecutionRegistry.Execution;
import io.github.malonetalk.model.bo.AccessScope;
import io.github.malonetalk.model.bo.ChatCommandBo;
import io.github.malonetalk.model.bo.ChatStreamEvent;
import io.github.malonetalk.model.bo.PreparedChatTurnBo;
import io.github.malonetalk.service.permission.SessionOwnershipService;
import io.github.malonetalk.service.provenance.AnswerProvenanceService;
import io.github.malonetalk.service.session.SessionService;
import io.github.malonetalk.service.session.impl.SessionChartHelper;
import io.opentelemetry.context.Context;
import io.opentelemetry.instrumentation.reactor.v3_1.ContextPropagationOperator;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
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
    private final ChatExecutionRegistry chatExecutions;
    private final ChatTurnPreparationService turnPreparation;
    private final AgentFactory agentFactory;
    private final SessionChartHelper charts;

    @Override
    public void cancel(int userId, String sessionId, String executionId) {
        ownership.requireOwnership(AccessScope.ownedBy(userId), sessionId);
        chatExecutions.cancel(sessionId, executionId);
    }

    @Override
    public Flux<ChatStreamEvent> chatStream(ChatCommandBo command) {
        ownership.requireOwnership(AccessScope.ownedBy(command.userId()), command.sessionId());
        Context otelContext = Context.current();
        return Flux.usingWhen(
                        Mono.fromSupplier(
                                () ->
                                        chatExecutions.start(
                                                command.sessionId(), command.executionId())),
                        execution ->
                                Flux.defer(() -> streamAgent(command, execution))
                                        .takeUntilOther(execution.cancellation())
                                        .doOnCancel(execution::cancel),
                        Execution::finish)
                .contextWrite(
                        ctx ->
                                ContextPropagationOperator.storeOpenTelemetryContext(
                                        ctx, otelContext))
                .onErrorResume(this::toErrorEvent)
                .concatWithValues(
                        ChatStreamEvent.builder()
                                .type(ChatStreamEventType.DONE)
                                .isLast(true)
                                .build());
    }

    private Flux<ChatStreamEvent> streamAgent(ChatCommandBo command, Execution execution) {
        PreparedChatTurnBo turn = turnPreparation.prepare(command, execution);
        var eventStream = new AgentEventStream();
        ReActAgent agent = agentFactory.create(turn.context(), eventStream);
        Session session = sessionService.getSession();
        String sessionId = turn.context().sessionId();
        agent.loadIfExists(session, sessionId);
        List<ChatStreamEvent> provenanceEvents = new ArrayList<>();

        // Agent 调用保留在取消链中；trace context 由 chatStream 统一传入 Reactor。
        return eventStream.stream(agent, turn.message())
                .doFinally(
                        signal ->
                                log.info(
                                        "SSE chat stream finished: sessionId={}, signal={}",
                                        sessionId,
                                        signal))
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
                                        sessionId, turn.answerId(), provenanceEvents, "COMPLETE"))
                .doFinally(signal -> finishTurn(agent, session, turn, provenanceEvents, signal));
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
        } finally {
            if (signal != SignalType.ON_COMPLETE)
                saveProvenance(sessionId, turn.answerId(), events, "PARTIAL");
        }
    }

    private void saveSession(
            ReActAgent agent, Session session, String sessionId, Optional<String> userInput) {
        agent.saveTo(session, sessionId);
        sessionService.recordActivity(sessionId, userInput);
    }

    private void saveProvenance(
            String sessionId, String answerId, List<ChatStreamEvent> events, String status) {
        try {
            answerProvenanceService.save(sessionId, answerId, events, status);
        } catch (RuntimeException e) {
            log.error(
                    "Failed to save answer provenance: sessionId={}, answerId={}",
                    sessionId,
                    answerId,
                    e);
        }
    }

    private Flux<ChatStreamEvent> toErrorEvent(Throwable exception) {
        ErrorResponse errorResponse = exceptionResponseMapper.resolve(exception);
        exceptionResponseMapper.logMapped(log, exception, errorResponse);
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
