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
package io.github.malonetalk.service.metric;

import io.github.malonetalk.model.bo.MetricChoiceBo;
import io.github.malonetalk.model.bo.MetricChoiceBo.Prompt;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.ToolResultBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.po.DatasourcePo;
import java.util.List;
import java.util.Optional;

/** 指标候选选择协议，区分模型查询与用户显式确认。 */
public interface MetricClarificationService {

    /** 清空会话中待确认的指标候选、已读版本和问题标识，用于会话删除或状态重置。 */
    void clearSession(String sessionId);

    /** 检索指标与维度。按用户已确认的 key 逐组重读，全部澄清后统一返回所选指标与独立命中。 */
    ToolResultBo lookup(
            ToolCallContext context,
            DatasourcePo datasource,
            UserContextBo user,
            Optional<String> metricKey,
            Optional<String> hint);

    /**
     * 复核当前组选项，只在需要用户选择时绑定提问。
     * @param context 原调用者和会话
     * @param toolCallId 本次提问的工具调用标识
     * @return 用户问题或模型重查指令，没有待处理的指标时返回 empty
     */
    Optional<Prompt> prepareQuestion(ToolCallContext context, String toolCallId);

    /** 仅接收已绑定指标问题的用户回复并重新校验候选版本；无匹配问题时返回 empty。 */
    Optional<String> acceptUserReply(ToolCallContext context, String toolCallId, String reply);

    /**
     * 记录用户对当前组的明确选择，复核权限和指标版本。
     * @param context 原调用者与会话
     * @param choiceId 本次展示的候选组标识
     * @param metricKey 用户选定的候选 key
     * @return 确认成功时为 true，组已切换、候选已变化或与已确认的 key 不符时为 false
     */
    boolean confirmChoice(ToolCallContext context, String choiceId, String metricKey);

    /**
     * 固定权限校验拒绝确认后，复核指标读取权限，仅在确已撤权时清除当前会话的待选状态。
     * @param context 被拒绝调用的用户与会话
     */
    void clearIfRevoked(ToolCallContext context);

    /** 要求当前会话没有未完成的指标澄清，否则阻止后续 SQL、导出等数据操作。 */
    void requireResolved(ToolCallContext context);

    /**
     * 执行前核对同一用户和会话中已读取的全部根指标，任一未读取、版本变化或仍待澄清时拒绝执行。
     * @param context 当前工具执行身份与会话
     * @param datasourceId 已获授权的数据源
     * @param versions 本次编译使用的根指标及其依赖闭包版本
     */
    void requireConfirmed(
            ToolCallContext context, Integer datasourceId, List<MetricChoiceBo> versions);
}
