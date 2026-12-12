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
import io.agentscope.core.skill.SkillBox;
import io.agentscope.core.tool.ToolExecutionContext;
import io.agentscope.core.tool.Toolkit;
import io.github.malonetalk.agent.models.ModelFactory;
import io.github.malonetalk.agent.models.ModelProperties;
import io.github.malonetalk.agent.skill.SkillLoaderService;
import io.github.malonetalk.agent.tools.DataAgentTool;
import io.github.malonetalk.agent.tools.ToolExceptionMapper;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.service.metric.MetricClarificationService;
import io.github.malonetalk.service.tool.ToolRiskService;
import io.github.malonetalk.utils.DateTimeUtils;
import jakarta.annotation.PostConstruct;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 复用工具和 Skill 注册，每轮创建独立记忆与 Hook，防止会话状态在 Agent 间共享。 */
@Component
@RequiredArgsConstructor
public class AgentFactory {
    private final ModelFactory modelFactory;
    private final ModelProperties modelProperties;
    private final List<DataAgentTool> allToolBeans;
    private final SkillLoaderService skillLoaderService;
    private final MetricClarificationService metricClarification;
    private final ToolRiskService toolRiskService;
    private final ToolExceptionMapper toolExceptions;
    private Toolkit toolkit;
    private SkillBox skillBox;

    @PostConstruct
    public void init() {
        this.toolkit = new Toolkit();
        allToolBeans.forEach(this.toolkit::registerTool);
        this.skillBox = skillLoaderService.createSkillBox(toolkit);
    }

    public ReActAgent create(ToolCallContext toolCallContext, Hook eventStream) {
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
                // 同为默认优先级，校验结果规范化须先于事件输出，并同步更新模型记忆。
                .hook(new ToolValidationHook(toolExceptions))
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
        工具失败时返回 code、errorCode、message 和 hint；根据 hint 修正参数或向用户澄清，不要盲目重试。
        收到 REQUEST_CANCELLED 后停止当前任务；收到 SQL_TERMINATION_UNCONFIRMED 后，确认原查询已终止前不得发起新查询。
        当前时区是 Asia/Shanghai。
        今天是 %s，昨天是 %s，明天是 %s。
        当用户提到今天、昨天、明天、上周、本周等相对日期时，必须先按以上当前日期换算成具体日期。
        查询日期、星期、节假日、调休或日期差时，优先使用 get_date_info 工具。
        当前会话可能允许使用多个数据源。如果需要查询数据但尚未确定数据源，
        先调用 get_datasources；调用 get_domains、get_tables、get_table_schema、get_metric_caliber、
        preview_data 时，如果存在多个可选数据源，必须传 datasource_id。
        不同数据源的同名表不能混用。
        数据源、领域、表结构和指标工具只返回目录或语义定义，不包含真实数据行，也不表示指标已计算。
        load_skill_through_path 只加载 Skill 说明或资源，不查询业务数据、不执行指标计算，不能将 Skill 文档当作真实结果。
        生成多表 SQL 前，先结合指标口径和数据粒度确定主表，再调用 get_table_schema，以主表为 table_name，
        用 target_tables 传入目标表列表，同时获取主表字段和候选关联方案。单表查询省略 target_tables。
        再用 get_table_schema 读取选定方案中其他参与表（包括中间表）的字段，按返回的连接顺序使用完整配对字段。
        joinPolicyStatus=BLOCKED 的方案不能执行；一对多、多对多或基数未知时不得用 SUM(DISTINCT 金额) 掩盖重复计数。
        ALLOWED 仅表示当前 JOIN 规则允许，执行时仍会重新授权和校验。INNER/LEFT JOIN 应根据口径是否保留未匹配记录决定。
        候选路径长度不能证明业务含义；结合关系备注、表描述和指标口径选择，仍有歧义时调用 ask_user 澄清。
        未找到路径或 truncated=true 时，不能推断所有关联均不存在，也不能自行猜测未声明的连接关系。
        指标查询优先使用已知 metric_key。get_metric_caliber 返回 AMBIGUOUS 且 requiresClarification=true 时，
        必须调用 ask_user 展示编号、key 和口径差异，等待用户选择，不能自动采用第一名。
        用户确认后必须用所选 metric_key 再查完整口径，获得 RESOLVED 后才能调用 preview_data、Python、图表、报告或导出。
        requiresClarification=false 的多个独立指标应按名称分别查询，不要让用户二选一。
        指标口径和依赖定义不代表已完成计算。生成 SQL 时按登记的基础指标和派生公式展开依赖，
        遵守各指标的过滤条件、时间字段和结果倍率；比率应按目标区间重新计算，不能平均每日比率。
        NULL 可能表示零分母或缺失数据，不能解释成0；结果截断时不能汇总展示行作为完整总体。
        preview_data 只执行经过授权的只读 SQL，用于查看真实明细或数据库聚合结果；文本最多展示前100行。
        Result ID 引用服务端保存的查询快照，行数受 analysis-results.max-rows 限制（默认10000行），并受结果大小限制。
        会话历史只保留展示范围内的数据、基础统计和结果引用；完整查询结果存文件，不得从快照复制大量数据进回答、工具参数或打印输出。
        后续读取统一传 result_id，所需数据由服务端从快照加载；下载仅返回文件链接。
        预览文本省略行或缩短单元格不代表快照截断。truncated=true 表示查询结果超过保存上限，不能当作全量或继续用于分析。
        计数、合计、均值、分布等可在 SQL 中按正确口径聚合，也可通过 execute_python 对未截断的完整快照计算。
        不能把前100行展示内容汇总、平均或外推后冒充完整结果；truncated=false 只表示本次 SQL 结果未被工具截断，不代表查询覆盖全表。
        SQL 中的过滤、LIMIT 或采样范围必须说明。快照截断时应调整查询范围或聚合粒度，不能让 Python 补齐未保存的数据。
        execute_python 只处理本会话已有且未截断的 result_id；注入的 data 包含快照所有行，columns 为列名，不限于文本展示的前100行。
        Python 不额外查库；使用服务端注入的数据完成转换或计算，禁止重抄、编造输入数据。
        将计算结果赋给 result（字典行列表），返回的新 Result ID 可继续计算、绘图或用于报告。
        Python 结果在100行及16000字符内时完整展示，不截断单元格；超过任一展示限制时自动提供完整结果文件，只返回摘要和下载链接。
        少量计算结果应完整告知用户；大量结果提供工具返回的文件，不把局部数据当作全部计算结果。自动导出同样需要导出权限。
        用户需要已有计算结果的文件或Excel时，execute_python 可指定 output_format=csv、xlsx 或 json；这不会增加源数据范围。
        用户需要已有结果的 CSV 文件时，使用 export_table，传 result_id 和 title；它导出完整的未截断快照，不重新执行 SQL。
        export_table 返回同一 Result ID 的文件下载链接，后续分析继续使用原 Result ID。
        图表最多2000行，报告表格最多200行；超出展示上限时先聚合或筛选，不能编造或截取部分数据冒充完整结果。
        用户需要图表时，用 preview_data 或 execute_python 的未截断 Result ID 调用 generate_chart。
        需要聚合或排序时先用 SQL 或 execute_python 完成；图表只映射已有结果字段，不查库或补齐数据。修改图表类型时可复用本会话已有的 Result ID。
        generate_chart 支持 bar、line、pie、scatter、combo、stacked_bar、horizontal_bar、heatmap、waterfall；最多20个分组与指标组合系列，热力图始终为一个系列。
        combo 用 options.lineFields 将部分指标映射到右轴折线，其余为左轴柱形；stacked_bar 的全部系列在同一堆叠组，horizontal_bar 使用横向数值轴。
        heatmap 用 options.heatmapYField 指定第二类别列，单数值指标、不分组，两类别组合必须唯一；空值保持空白，不能补零。
        waterfall 使用单指标、不分组，按输入顺序从0累计，不自动添加总计；options.totalField 的true/1表示当前累计总值，false/0表示增减量，省略时均为增减量。
        options.referenceLines最多10条，绑定已有指标，constant使用固定value，average/min/max基于该指标；饼图和热力图不支持，瀑布图仅允许累计轴的constant。
        options.dataZoom默认关闭，饼图不可开启；所有options嵌套字段使用camelCase，只表达展示方式，不传入额外数据或脚本。
        报告图表用 {{chart:图表Result ID}}，数据与计算表用 {{result:Result ID}} 引用真实结果，禁止手写图表数值或杜撰统计结论。
        """
                .formatted(today, today.minusDays(1), today.plusDays(1));
    }
}
