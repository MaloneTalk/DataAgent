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
package io.github.malonetalk.agent;

import io.agentscope.core.ReActAgent;
import io.agentscope.core.hook.Hook;
import io.agentscope.core.memory.InMemoryMemory;
import io.agentscope.core.memory.Memory;
import io.agentscope.core.skill.SkillBox;
import io.agentscope.core.tool.ToolExecutionContext;
import io.agentscope.core.tool.Toolkit;
import io.github.malonetalk.agent.skill.SkillLoaderService;
import io.github.malonetalk.agent.tools.AgentSdkToolkitRegistrar;
import io.github.malonetalk.helper.tool.ToolExceptionMapper;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.service.metric.MetricClarificationService;
import io.github.malonetalk.service.tool.ToolRiskService;
import io.github.malonetalk.spi.model.ModelConfigBo;
import io.github.malonetalk.spi.model.ModelFactory;
import io.github.malonetalk.utils.DateTimeUtils;
import jakarta.annotation.PostConstruct;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 复用工具和 Skill 注册，每轮创建独立记忆与 Hook，防止会话状态在 Agent 间共享。 */
@Component
@RequiredArgsConstructor
public class AgentFactory {
    private final ModelFactory modelFactory;
    private final AgentSdkToolkitRegistrar toolRegistrar;
    private final SkillLoaderService skillLoaderService;
    private final MetricClarificationService metricClarification;
    private final ToolRiskService toolRiskService;
    private final ToolExceptionMapper toolExceptions;
    private Toolkit toolkit;
    private SkillBox skillBox;

    @PostConstruct
    public void init() {
        this.toolkit = new Toolkit();
        toolRegistrar.registerSdkTools(toolkit, toolExceptions);
        this.skillBox = skillLoaderService.createSkillBox(toolkit);
    }

    public ReActAgent create(
            ToolCallContext toolCallContext, Hook eventStream, ModelConfigBo modelConfig) {
        var memory = new InMemoryMemory();
        ToolExecutionContext context =
                ToolExecutionContext.builder()
                        .register(toolCallContext)
                        .register(Memory.class, memory)
                        .build();
        return ReActAgent.builder()
                .name("DataAgent")
                .sysPrompt(systemPrompt())
                .model(modelFactory.getInstance(modelConfig))
                .toolkit(toolkit)
                .toolExecutionContext(context)
                .hook(new MetricClarificationHook(toolCallContext, metricClarification))
                .hook(new DangerousOperationHook(toolCallContext, toolRiskService))
                // 同为默认优先级，校验结果规范化须先于事件输出，并同步更新模型记忆。
                .hook(new ToolValidationHook(toolExceptions))
                .hook(eventStream)
                .skillBox(skillBox)
                .memory(memory)
                // SDK 默认 10 轮后强制总结，且没有无限模式。用最大正整数让任务自然完成或由用户取消。
                .maxIters(Integer.MAX_VALUE)
                .enablePendingToolRecovery(true)
                .build();
    }

    private String systemPrompt() {
        LocalDate today = LocalDate.now(DateTimeUtils.DEFAULT_ZONE);
        return """
        你是数据分析助手。今天是 %s（%s），相对日期先换算为具体日期。
        查询前确认数据源、表结构和指标口径。多数据源时显式传 datasource_id，不混用同名表。有歧义时用 ask_user 澄清。
        结合上下文和用户最新修正确定要输出的指标，保留口径限定。只检索这些目标，用 query_metrics 执行已核对的指标，不自行改写口径，也不把排除项、筛选条件或公式依赖当成输出指标。
        数据结论必须来自实际查询或计算，说明筛选、采样和 LIMIT 范围。不得把定义、Skill 说明或局部预览当作统计结果。
        后续分析、绘图、报告和导出复用本会话未截断的 result_id，避免复制大批数据。
        工具失败按 hint 修正，无法推进时说明原因并停止，禁止盲目重试。
        收到 REQUEST_CANCELLED 立即停止。收到 SQL_TERMINATION_UNCONFIRMED 后，确认原查询终止前不得发起新查询。
        """
                .formatted(today, DateTimeUtils.DEFAULT_ZONE);
    }
}
