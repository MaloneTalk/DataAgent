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
import java.util.List;
import java.util.Optional;

/** 指标候选选择协议，区分模型查询与用户显式确认。 */
public interface MetricClarificationService {

    /** 清空会话中待确认的指标候选、已读版本和问题标识，用于会话删除或状态重置。 */
    void clearSession(String sessionId);

    /**
     * 检索指标与维度，按当前权限复核原问题的全部命中。仅在所有组澄清后记录已读版本。
     * @param context 当前调用者与会话
     * @param datasourceId 当前会话选定的数据源
     * @param metricKey 精确检索的标识，重读时须与用户确认的标识一致
     * @param hint 检索词或原问题，逐组重读时沿用首次检索的值
     * @return 口径与维度、待选候选、重查或取消提示
     */
    ToolResultBo lookup(
            ToolCallContext context,
            Integer datasourceId,
            Optional<String> metricKey,
            Optional<String> hint);

    /**
     * 复核当前组选项，只在需要用户选择指标或同意取消时绑定提问。
     * @param context 原调用者和会话
     * @param toolCallId 本次提问的工具调用标识
     * @return 用户问题或模型重查指令，没有待处理的指标时返回 empty
     */
    Optional<Prompt> prepareQuestion(ToolCallContext context, String toolCallId);

    /** 仅接收已绑定指标问题的用户回复并重新校验候选版本；无匹配问题时返回 empty。 */
    Optional<String> acceptUserReply(ToolCallContext context, String toolCallId, String reply);

    /**
     * 复核权限和指标版本，记录当前组的明确选择或取消无法恢复的澄清。
     * @param context 原调用者与会话
     * @param choiceId 当前候选组或取消请求的标识
     * @param metricKey 用户选定的候选 key，仅在用户明确同意取消无法恢复的澄清时传 empty
     * @return 确认或取消生效时为 true，标识已失效或操作与当前状态不符时为 false
     */
    boolean confirmChoice(ToolCallContext context, String choiceId, Optional<String> metricKey);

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
