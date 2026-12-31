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

import io.agentscope.core.message.ToolResultBlock;
import io.github.malonetalk.common.ToolCallConstants;
import io.github.malonetalk.enums.ChatStreamEventType;
import io.github.malonetalk.exception.ExceptionResponseMapper;
import io.github.malonetalk.helper.session.ToolResultHandler;
import io.github.malonetalk.model.bo.ChatStreamEvent;
import io.github.malonetalk.model.bo.ChatStreamEvent.ToolResultInfo;
import io.github.malonetalk.model.bo.ReportResponse;
import io.github.malonetalk.model.converter.SessionToolResultConverter;
import io.github.malonetalk.service.asset.ReportQueryService;
import java.util.Optional;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** 读取已生成的报告内容并转换为报告事件；调用方须先完成所属会话的访问检查。 */
@Slf4j
@Component
@AllArgsConstructor
public class GenerateReportToolResultHandler implements ToolResultHandler {

    private final ReportQueryService reportService;
    private final SessionToolResultConverter toolResults;
    private final ExceptionResponseMapper exceptionResponses;

    /** 识别带成功前缀的报告生成工具结果，尚不解析报告 ID 或读取报告。 */
    @Override
    public boolean supports(ToolResultBlock block, String text) {
        String t = text == null ? "" : text.replace("\"", "").trim();
        return ToolCallConstants.GENERATE_REPORT.equals(block.getName())
                && t.startsWith(ToolCallConstants.SUCCESS_PREFIX);
    }

    /** 解析报告 ID 并读取正文；解析或读取失败时记录日志，回退到通用工具事件转换。 */
    @Override
    public ChatStreamEvent handle(
            ToolResultBlock block, String text, String messageId, boolean isLast) {
        try {
            Integer reportId =
                    Integer.parseInt(
                            text.replace("\"", "")
                                    .substring(ToolCallConstants.SUCCESS_PREFIX.length()));
            ReportResponse reportResponse = reportService.findById(reportId);
            return ChatStreamEvent.builder()
                    .type(ChatStreamEventType.REPORT)
                    .messageId(messageId)
                    .isLast(isLast)
                    .content(text)
                    .toolResult(
                            new ToolResultInfo(
                                    block.getId(),
                                    block.getName(),
                                    reportResponse.content(),
                                    block.isSuspended()))
                    .build();
        } catch (Exception e) {
            exceptionResponses.logMapped(
                    log,
                    e,
                    exceptionResponses.resolve(e),
                    "operation=report.display mode=degraded");
            return toolResults.toEvent(block, text, Optional.ofNullable(messageId), isLast);
        }
    }
}
