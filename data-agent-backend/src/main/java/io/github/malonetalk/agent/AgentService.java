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
package io.github.malonetalk.agent;

import io.agentscope.core.ReActAgent;
import io.agentscope.core.hook.Hook;
import io.agentscope.core.memory.InMemoryMemory;
import io.agentscope.core.memory.Memory;
import io.agentscope.core.message.ContentBlock;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.message.ToolUseBlock;
import io.agentscope.core.session.Session;
import io.agentscope.core.skill.SkillBox;
import io.agentscope.core.tool.ToolExecutionContext;
import io.agentscope.core.tool.Toolkit;
import io.github.malonetalk.agent.models.ModelFactory;
import io.github.malonetalk.agent.models.ModelProperties;
import io.github.malonetalk.agent.provenance.AnswerProvenanceService;
import io.github.malonetalk.agent.skill.SkillLoaderService;
import io.github.malonetalk.agent.tools.DataAgentTool;
import io.github.malonetalk.agent.tools.ToolCallConstants;
import io.github.malonetalk.convertor.EventConverter;
import io.github.malonetalk.dto.ChatRequest;
import io.github.malonetalk.dto.ChatStreamEvent;
import io.github.malonetalk.enums.ChatStreamEventType;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.exception.ErrorResponse;
import io.github.malonetalk.exception.ExceptionResponseMapper;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.service.ChatExecutionService;
import io.github.malonetalk.service.ChatExecutionService.Execution;
import io.github.malonetalk.service.DataPermissionService;
import io.github.malonetalk.service.DatasourceService;
import io.github.malonetalk.service.MetricClarificationService;
import io.github.malonetalk.service.PermissionService;
import io.github.malonetalk.service.SessionDatasourceService;
import io.github.malonetalk.service.ToolRiskService;
import io.github.malonetalk.utils.DateTimeUtils;
import io.opentelemetry.context.Context;
import io.opentelemetry.instrumentation.reactor.v3_1.ContextPropagationOperator;
import jakarta.annotation.PostConstruct;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.SignalType;
import reactor.core.scheduler.Schedulers;

@Slf4j
@Service
@RequiredArgsConstructor
public class AgentService {

    private final ModelFactory modelFactory;
    private final List<DataAgentTool> allToolBeans;
    private final ModelProperties modelProperties;
    private final SessionService sessionService;
    private final SessionDatasourceService sessionDatasourceService;
    private final SkillLoaderService skillLoaderService;
    private final ExceptionResponseMapper exceptionResponseMapper;
    private final EventConverter eventConverter;
    private final DatasourceService datasourceService;
    private final AnswerProvenanceService answerProvenanceService;
    private final PermissionService permissions;
    private final DataPermissionService dataPermissions;
    private final MetricClarificationService metricClarification;
    private final ChatExecutionService chatExecutions;
    private final ToolRiskService toolRiskService;
    private Toolkit toolkit;
    private SkillBox skillBox;

    @PostConstruct
    public void init() {
        this.toolkit = new Toolkit();
        allToolBeans.forEach(this.toolkit::registerTool);
        this.skillBox = skillLoaderService.createSkillBox(toolkit);
    }

    public Flux<ChatStreamEvent> chatStream(
            int userId,
            String sessionId,
            String userInput,
            List<ChatRequest.ToolResultInput> toolResults,
            List<Integer> datasourceIds,
            Optional<String> executionId) {
        Context otelContext = Context.current();
        return Flux.usingWhen(
                        Mono.fromSupplier(() -> chatExecutions.start(sessionId, executionId)),
                        execution ->
                                Flux.defer(
                                                () ->
                                                        streamAgent(
                                                                userId,
                                                                sessionId,
                                                                userInput,
                                                                toolResults,
                                                                datasourceIds,
                                                                execution))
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

    private Flux<ChatStreamEvent> streamAgent(
            int userId,
            String sessionId,
            String userInput,
            List<ChatRequest.ToolResultInput> toolResults,
            List<Integer> datasourceIds,
            Execution execution) {
        var user = permissions.require(userId, PermissionEnum.ANALYSIS_CHAT_USE);
        // Verify unique ownership before loading memory or binding a datasource.
        sessionService.requireOwnership(userId, sessionId);
        boolean resuming = toolResults != null && !toolResults.isEmpty();
        Optional<String> userText = resuming ? Optional.empty() : Optional.ofNullable(userInput);
        List<Integer> requestedDatasourceIds =
                resuming ? sessionDatasourceService.findDatasourceIds(sessionId) : datasourceIds;
        if (resuming && requestedDatasourceIds.isEmpty())
            throw BusinessException.of(ErrorCode.BOUND_DATASOURCE_UNAVAILABLE);
        List<Integer> allowedDatasourceIds = resolveDatasourceIds(user, requestedDatasourceIds);
        if (!resuming)
            sessionDatasourceService.replaceSessionDatasources(
                    sessionId, allowedDatasourceIds, user);
        var eventStream = new AgentEventStream();
        ToolCallContext toolContext =
                ToolCallContext.builder()
                        .sessionId(sessionId)
                        .userId(userId)
                        .datasourceIds(allowedDatasourceIds)
                        .execution(Optional.of(execution))
                        .build();
        validateClientToolResults(userId, sessionId, toolResults);
        if (resuming) {
            toolResults =
                    toolResults.stream()
                            .map(
                                    result ->
                                            metricClarification
                                                    .acceptUserReply(
                                                            toolContext,
                                                            result.toolCallId(),
                                                            result.output())
                                                    .map(
                                                            output ->
                                                                    new ChatRequest.ToolResultInput(
                                                                            result.toolCallId(),
                                                                            result.toolName(),
                                                                            output))
                                                    .orElse(result))
                            .toList();
        }
        ReActAgent agent = createAgent(toolContext, eventStream);
        Session session = sessionService.getSession();
        agent.loadIfExists(session, sessionId);
        Msg userMsg = buildUserMessage(userInput, toolResults);
        String answerId =
                toolResults == null || toolResults.isEmpty()
                        ? userMsg.getId()
                        : sessionService.getLatestUserMessageId(sessionId).orElse(userMsg.getId());
        List<ChatStreamEvent> provenanceEvents = new ArrayList<>();

        // trace context 已在 chatStream 种入 Reactor context，agentscope 会自动沿用同一 traceId。
        return eventStream.stream(agent, userMsg)
                .doFinally(
                        signalType ->
                                log.info(
                                        "SSE chat stream finished: sessionId={}, signal={}",
                                        sessionId,
                                        signalType))
                .subscribeOn(Schedulers.boundedElastic())
                .flatMapIterable(eventConverter::map)
                .doOnNext(
                        event -> {
                            if (event.toolCall() != null || event.toolResult() != null)
                                provenanceEvents.add(event);
                        })
                .doOnComplete(
                        () -> saveProvenance(sessionId, answerId, provenanceEvents, "COMPLETE"))
                .doFinally(
                        signalType -> {
                            try {
                                saveSession(agent, session, sessionId, userText);
                            } finally {
                                if (signalType != SignalType.ON_COMPLETE) {
                                    saveProvenance(
                                            sessionId, answerId, provenanceEvents, "PARTIAL");
                                }
                            }
                        });
    }

    private void saveSession(
            ReActAgent agent, Session session, String sessionId, Optional<String> userInput) {
        agent.saveTo(session, sessionId);
        sessionService.recordActivity(sessionId, userInput);
    }

    private List<Integer> resolveDatasourceIds(
            UserContextBo user, List<Integer> requestedDatasourceIds) {
        Set<Integer> accessible = dataPermissions.accessibleDatasourceIds(user);
        List<Integer> requested =
                requestedDatasourceIds == null
                        ? List.of()
                        : requestedDatasourceIds.stream()
                                .filter(Objects::nonNull)
                                .distinct()
                                .toList();

        if (requested.isEmpty()) {
            if (accessible.isEmpty()) {
                throw BusinessException.of(ErrorCode.FORBIDDEN, "No accessible datasource.");
            }
            return accessible.stream().sorted().toList();
        }

        Set<Integer> activeIds =
                datasourceService.findActiveByIds(requested).stream()
                        .map(DatasourcePo::getId)
                        .collect(Collectors.toSet());
        for (Integer datasourceId : requested) {
            if (!activeIds.contains(datasourceId)) {
                throw BusinessException.of(
                        ErrorCode.BAD_REQUEST, "Datasource unavailable: " + datasourceId);
            }
            if (!accessible.contains(datasourceId)) {
                throw BusinessException.of(
                        ErrorCode.FORBIDDEN, "Datasource access denied: " + datasourceId);
            }
        }
        return requested;
    }

    private void validateClientToolResults(
            int userId, String sessionId, List<ChatRequest.ToolResultInput> toolResults) {
        if (toolResults != null && !toolResults.isEmpty()) {
            var pending =
                    sessionService.getSessionDebug(sessionId, userId).stream()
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
                throw BusinessException.of(ErrorCode.FORBIDDEN);
            }
        }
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

    private Msg buildUserMessage(String userInput, List<ChatRequest.ToolResultInput> toolResults) {
        if (toolResults == null || toolResults.isEmpty()) {
            String text = userInput != null ? userInput : "";
            return Msg.builder().textContent(text).build();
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

    private Flux<ChatStreamEvent> toErrorEvent(Throwable exception) {
        ErrorResponse errorResponse = exceptionResponseMapper.resolve(exception);
        exceptionResponseMapper.logMapped(log, exception, errorResponse);
        return Flux.just(
                ChatStreamEvent.builder()
                        .type(ChatStreamEventType.ERROR)
                        .isLast(true)
                        .content(errorResponse.message())
                        .errorCode(errorResponse.errorCode().getCode())
                        .build());
    }

    private ReActAgent createAgent(ToolCallContext toolCallContext, Hook eventStream) {
        var memory = new InMemoryMemory();
        ToolExecutionContext context =
                ToolExecutionContext.builder()
                        .register(toolCallContext)
                        .register(Memory.class, memory)
                        .build();
        return ReActAgent.builder()
                .name("DataAgent")
                .sysPrompt(systemPrompt())
                .model(modelFactory.getInstance(modelProperties))
                .toolkit(toolkit)
                .toolExecutionContext(context)
                .hook(new MetricClarificationHook(toolCallContext, metricClarification))
                .hook(new DangerousOperationHook(toolCallContext, toolRiskService))
                .hook(eventStream)
                .skillBox(skillBox)
                .memory(memory)
                .maxIters(10)
                .enablePendingToolRecovery(true)
                .build();
    }

    private String systemPrompt() {
        LocalDate today = LocalDate.now(DateTimeUtils.DEFAULT_ZONE);
        return """
        你是一个数据助手，可以帮助用户查询数据库中的数据。
        当前时区是 Asia/Shanghai。
        今天是 %s，昨天是 %s，明天是 %s。
        当用户提到今天、昨天、明天、上周、本周等相对日期时，必须先按以上当前日期换算成具体日期。
        查询日期、星期、节假日、调休或日期差时，优先使用 get_date_info 工具。
        当前会话可能允许使用多个数据源。如果需要查询数据但尚未确定数据源，
        先调用 get_datasources；调用 get_tables、get_table_schema、get_metric_caliber、
        execute_sql 或 export_table 时，如果存在多个可选数据源，必须传 datasource_id。
        不同数据源的同名表不能混用。
        生成多表 SQL 前，先结合指标口径和数据粒度确定主表，再调用 get_table_schema，以主表为 table_name，
        用 target_tables 传入目标表列表，同时获取主表字段和候选关联方案。单表查询省略 target_tables。
        再用 get_table_schema 读取选定方案中其他参与表（包括中间表）的字段，按返回的连接顺序使用完整配对字段。
        joinPolicyStatus=BLOCKED 的方案不能执行；一对多、多对多或基数未知时不得用 SUM(DISTINCT 金额) 掩盖重复计数。
        ALLOWED 仅表示当前 JOIN 规则允许，执行时仍会重新授权和校验。INNER/LEFT JOIN 应根据口径是否保留未匹配记录决定。
        候选路径长度不能证明业务含义；结合关系备注、表描述和指标口径选择，仍有歧义时调用 ask_user 澄清。
        未找到路径或 truncated=true 时，不能推断所有关联均不存在，也不能自行猜测未声明的连接关系。
        指标查询优先使用已知 metric_key。get_metric_caliber 返回 AMBIGUOUS 且 requiresClarification=true 时，
        必须调用 ask_user 展示编号、key 和口径差异，等待用户选择，不能自动采用第一名。
        用户确认后必须用所选 metric_key 再查完整口径，获得 RESOLVED 后才能执行 SQL、Python、图表、报告或导出。
        requiresClarification=false 的多个独立指标应按名称分别查询，不要让用户二选一。
        指标口径和依赖定义不代表已完成计算。生成 SQL 时按登记的基础指标和派生公式展开依赖，
        遵守各指标的过滤条件、时间字段和结果倍率；比率应按目标区间重新计算，不能平均每日比率。
        NULL 可能表示零分母或缺失数据，不能解释成0；结果截断时不能汇总展示行作为完整总体。
        execute_sql 只展示最多50行预览和存储结果统计；预览并非完整数据，完整结果通过返回的 Result ID 引用。
        大样本筛选、统计、回归、相关性和异常检测使用 execute_python 处理完整注入数据。
        Python 只能通过 result_id 使用服务端注入的 data、columns，禁止在代码中重抄查询数据。
        将计算结果赋给 result（字典行列表），返回的新 Result ID 可继续计算、绘图或用于报告。
        用户需要数据文件或Excel时，execute_python 指定 output_format=csv、xlsx 或 json，直接提供工具返回的下载链接。
        图表最多2000行，报告表格最多200行；大结果先聚合为小结果，完整明细通过文件下载。
        用户需要图表时，用 execute_sql 或 execute_python 的 Result ID 调用 generate_chart。
        SQL 负责聚合与排序；绘图只指定字段映射。修改图表类型时可复用本会话已有的 Result ID。
        报告图表用 {{chart:图表Result ID}}，数据与计算表用 {{result:Result ID}} 引用，禁止手写图表数值。
        """
                .formatted(today, today.minusDays(1), today.plusDays(1));
    }
}
