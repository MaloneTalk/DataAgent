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
package io.github.malonetalk.service.session.impl;

import io.agentscope.core.message.Msg;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.exception.ExceptionResponseMapper;
import io.github.malonetalk.model.bo.ChartPayloadBo;
import io.github.malonetalk.model.bo.ChatStreamEvent;
import io.github.malonetalk.model.bo.ChatStreamEvent.ToolResultInfo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.TurnItem;
import io.github.malonetalk.model.converter.ChartConverter;
import io.github.malonetalk.service.asset.ChartService;
import io.github.malonetalk.service.session.SessionChartService;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/** 仅在发送响应时按当前权限填充图表数据；不修改 SDK 消息或持久会话中的轻量引用。 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SessionChartServiceImpl implements SessionChartService {
    private final ChartService charts;
    private final ChartConverter converter;
    private final ExceptionResponseMapper exceptionResponses;

    /** 为实时工具结果补齐展示数据，其他事件及原工具失败按原样透传。 */
    @Override
    public ChatStreamEvent hydrate(
            ChatStreamEvent event, List<Msg> messages, ToolCallContext context) {
        return Optional.ofNullable(event.toolResult())
                .filter(tool -> "generate_chart".equals(tool.name()))
                .filter(tool -> !tool.metadata().containsKey("errorCode"))
                .filter(
                        tool ->
                                tool.metadata().get(ChartPayloadBo.METADATA_KEY)
                                        instanceof Map<?, ?>)
                .map(tool -> hydrateChart(event, tool, messages, context))
                .orElse(event);
    }

    /** 对历史回放执行同样的授权加载；单个图表不可用时保留该轮其他文本和工具轨迹。 */
    @Override
    public List<TurnItem> hydrate(
            List<TurnItem> turns, List<Msg> messages, ToolCallContext context) {
        return turns.stream()
                .map(
                        turn ->
                                new TurnItem(
                                        turn.role(),
                                        turn.content(),
                                        turn.traceSteps().stream()
                                                .map(event -> hydrate(event, messages, context))
                                                .toList()))
                .toList();
    }

    private ChatStreamEvent hydrateChart(
            ChatStreamEvent event,
            ToolResultInfo tool,
            List<Msg> messages,
            ToolCallContext context) {
        var reference = (Map<?, ?>) tool.metadata().get(ChartPayloadBo.METADATA_KEY);
        var metadata = new LinkedHashMap<>(tool.metadata());
        // 旧会话可能内嵌数据；授权失败时同样不能把这些历史数据继续返回。
        metadata.remove(ChartPayloadBo.METADATA_KEY);
        String output = Objects.toString(tool.output(), "");
        try {
            String resultId =
                    Optional.ofNullable(reference.get("resultId"))
                            .filter(String.class::isInstance)
                            .map(String.class::cast)
                            .orElseThrow(
                                    () ->
                                            BusinessErrorBuilder.forType(
                                                            ErrorType.RESULT_UNAVAILABLE)
                                                    .toException());
            var chart = charts.resolve(resultId, messages, context);
            metadata.put(ChartPayloadBo.METADATA_KEY, converter.toMetadata(chart));
        } catch (BusinessException exception) {
            // 取消仍交回执行链；这里只降级图表展示失败，不拦截其他事件的业务错误。
            if (exception.getErrorCode() == ErrorCode.REQUEST_CANCELLED) throw exception;
            var error = exception.getErrorResponse();
            exceptionResponses.logMapped(
                    log, exception, error, "operation=chart.display mode=degraded");
            output += "\n图表暂不可用：" + error.message() + "\n" + error.hint();
        }
        return event.toBuilder()
                .toolResult(
                        new ToolResultInfo(
                                tool.id(), tool.name(), output, tool.suspended(), metadata))
                .build();
    }
}
