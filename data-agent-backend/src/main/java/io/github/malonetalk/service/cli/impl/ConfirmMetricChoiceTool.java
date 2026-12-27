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
package io.github.malonetalk.service.cli.impl;

import io.agentscope.core.tool.ToolParam;
import io.github.malonetalk.annotation.CliTool;
import io.github.malonetalk.annotation.RequirePermission;
import io.github.malonetalk.common.ToolCallConstants;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.ToolResultBo;
import io.github.malonetalk.service.metric.MetricClarificationService;
import io.github.malonetalk.spi.DataAgentTool;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 外部 Agent 使用的指标选择确认工具；仅通过 @CliTool 暴露，不注册到内置聊天 Agent。 */
@Component
@RequiredArgsConstructor
public class ConfirmMetricChoiceTool implements DataAgentTool {

    private final MetricClarificationService clarification;

    @RequirePermission(value = PermissionEnum.SEMANTIC_METRIC_READ, userId = "#ctx.userId()")
    @CliTool(
            name = ToolCallConstants.CONFIRM_METRIC_CHOICE,
            description =
                    """
                    使用当前候选组的 choiceId 记录用户明确选择的指标 key。
                    仅在用户从 get_metric_caliber 返回的候选中明确选定后调用；调用后需使用同一会话，传选定的 metric_key 和原始 hint 重新调用 get_metric_caliber。若仍为 AMBIGUOUS，请用户选择当前组并重复确认，取得 RESOLVED 后才能执行数据查询。
                    仅在 CANCEL_REQUIRED 且用户同意取消时传 choice_id 和 cancel=true，省略 metric_key。metadata.cancelled=true 后可缩小范围重新检索。
                    返回 metadata.confirmed=false 表示本次选择未生效，请用原始 hint 重新检索，省略 metric_key。仅在 AMBIGUOUS 时再次选择指标。
                    """)
    public ToolResultBo confirmMetricChoice(
            @ToolParam(name = "choice_id", required = true, description = "当前组返回的 choiceId，每组分别传入。")
                    String choiceId,
            @ToolParam(
                            name = "metric_key",
                            required = false,
                            description = "用户明确选择的指标稳定 key，与 cancel=true 互斥。")
                    String metricKey,
            @ToolParam(
                            name = "cancel",
                            required = false,
                            description = "仅在 CANCEL_REQUIRED 且用户同意取消时传 true。")
                    Boolean cancel,
            ToolCallContext ctx) {
        boolean cancelling = Boolean.TRUE.equals(cancel);
        if (choiceId.isBlank())
            throw BusinessErrorBuilder.forType(ErrorType.TOOL_PARAMETER_MISSING)
                    .format("choice_id")
                    .toException();
        if (!cancelling && (metricKey == null || metricKey.isBlank()))
            throw BusinessErrorBuilder.forType(ErrorType.TOOL_PARAMETER_MISSING)
                    .format("metric_key")
                    .toException();
        if (cancelling && metricKey != null)
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("取消时请省略 metric_key。")
                    .toException();
        boolean confirmed =
                clarification.confirmChoice(ctx, choiceId, Optional.ofNullable(metricKey));
        if (cancelling)
            return new ToolResultBo(
                    confirmed ? "本轮指标澄清已取消，请缩小范围重新检索。" : "本次取消未生效，请重新获取当前澄清状态。",
                    Map.of("cancelled", confirmed));
        String text =
                confirmed
                        ? "指标选择已确认。请使用同一会话，传选定的 metric_key 和原始 hint 重新调用 get_metric_caliber。"
                                + "若仍为 AMBIGUOUS，请用户选择当前组。仅在 RESOLVED 后继续查询。"
                        : "本次选择未生效。请用原始 hint 重新检索，省略 metric_key。仅在 AMBIGUOUS 时再次选择指标。";
        return new ToolResultBo(text, Map.of("confirmed", confirmed));
    }
}
