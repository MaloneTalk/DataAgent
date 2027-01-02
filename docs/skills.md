# Skill 使用指南

Skill 是 Data Agent 的可复用流程模块，告诉 Agent 按什么步骤、用哪些工具完成任务。每个 Skill 由 `skills/<skill-name>/SKILL.md` 文件描述。

## SKILL.md 格式

```markdown
---
name: my-custom-skill
description: 一句话描述这个 Skill 做什么。
---

# My Custom Skill

你是一个 XXX 助手。当用户提出 XXX 相关问题时，按以下步骤操作：

1. 使用 `get_datasources` 确认目标数据源
2. 用 `get_domains` 选择数据域。`get_tables` 可用 `hint` 和 `top_k` 按业务词检索，结合 `matchedColumns` 和数据粒度核对表。`get_table_schema` 可用 `hint` 和 `top_k` 筛选字段，不传检索词和目标表时读取完整字段、业务键和可见出向关系。
3. 用 `get_metric_caliber` 检索。已知标识时用 `metric_key` 精确查询。否则优先用 `targets` 逐项传完整名称或别名，保留业务限定，只传最终目标。例如“不看退款额，只看净销售额和订单数，按城市分组”传 `{"targets":["净销售额","订单数"],"dimension_hints":["城市"]}`。单个目标也放入 `targets`，不要传问题原句。区分查询日期和指标限定，例如“上月的7日留存率”提取“7日留存率”。重读保留原始输入（原顺序的 `targets`）。
   - `PARTIAL` 表示有目标未完整匹配。查看 `targets` 各项的 `status` 和 `suggestions`。即使其他目标已匹配或有歧义，本批也不会进入确认流程或取得执行口径。保留全部目标，核对缺项后整批重查。用户明确接受替代口径后才能替换对应目标。
   - 仅在整批 `RESOLVED` 后核对名称、说明、`valueType`、`unit` 和 `currencyCode`（如有）。
   - `AMBIGUOUS` 表示完整匹配到多个可读口径，须请用户明确选择。用 `ask_user` 展示当前组候选的来源表和可见时间列，请用户选择，再按选定 key 和原始输入重读。
   - `REREAD_REQUIRED` 时用 `confirmedMetricKey` 和原始输入直接重读。
   - `restartRequired=true` 时用原始输入重查，省略 `metric_key`。
   - 任一组均可回复“取消本轮”放弃整轮澄清。当前组无合适候选、遇到 `CANCEL_REQUIRED` 或找不回原始输入时用 `ask_user` 征求用户意见。取消生效后再重新检索。
4. 在同一会话、同一数据源下确认 `RESOLVED` 已覆盖要查询的所有指标，再用 `query_metrics` 传入 `metric_keys` 查询。分组或筛选前用 `get_table_schema` 核对字段。口径变化时重新读取，无法执行时说明原因，不用手写 SQL 替代
5. 普通查询先用 `get_table_schema` 获取字段，多表场景传 `target_tables` 查询候选路径，只采用 `ALLOWED` 方案，再读取其他参与表和中间表的字段。使用 `preview_data` 执行只读 SELECT
6. 多数据源时在上述工具中显式传入 `datasource_id`。两种查询均返回有界预览与 `result_id`，完整结果保存在快照中
7. 检查 `truncated`，只有未截断结果才能作为 Python、图表、报告或导出的完整输入；预览省略不等于快照被截断。需要图表时，用返回的 Result ID 调用 `generate_chart`

## 注意事项

- `execute_python` 必填 `result_id`、`code`，按需读取完整快照为 `data`、`columns`，再将计算行赋给 `result`；结果不超过 100 行且完整文本不超过 16000 字符时完整展示，不截单元格，否则自动导出完整文件，仅返回摘要和下载链接
- 自动导出同样要求 `asset:export:create`；缺少权限时应缩小计算结果或取得权限，不能越权导出，也不能截取一部分当完整结果返回。不要用 `print` 把数据带入会话
- `export_table` 必填 `result_id`、`title`，直接将本会话未截断结果导出为 CSV；行数上限由 `analysis-results.max-rows` 控制，默认 10000 行，不重新查询
- Python 的可选 `output_format` 用于导出本次计算结果；只下载已有结果时直接用 `export_table`
- 图表沿用 `result_id` 和顶层 snake_case 字段；可选 `options` 内使用 camelCase。`combo` 的 `lineFields` 指定右轴折线，其他指标使用左轴柱形；`heatmapYField` 指定第二类别；瀑布图 `totalField` 的 true / 1 表示绝对累计值，省略时全部为增减量。业务指标先计算再绘图，不让图表自动计算留存、相关性或归因
```

- **frontmatter**（必填）：`name`（Skill 标识）、`description`（用途说明）。
- **正文**：写清流程步骤和可用工具，由 AgentScope 的 `SkillBox` 注册给 Agent 使用。可引用的工具列表见 [architecture.md](architecture.md#7-agent-内置工具)。Skill 不授予权限，工具仍按当前用户权限和数据范围执行。

## 添加自定义 Skill

直接把 Skill 目录放入项目根目录的 `skills/` 下即可：

```bash
mkdir -p skills/my-skill
# 编写 skills/my-skill/SKILL.md
```

默认文件系统路径为 `./skills`，相对于后端进程工作目录解析。从 `data-agent-backend/` 启动时，仓库根目录的 Skill 应通过 `../skills` 加载：

```bash
cd data-agent-backend
mvn spring-boot:run "-Dspring-boot.run.arguments=--io.github.malonetalk.skill.filesystem[0].path=../skills"
```

启动日志会显示解析后的绝对路径及 `Registered skill` 记录，可据此确认是否加载成功。`AgentFactory.init()` 在启动时创建工具箱与 SkillBox；新增或修改本地 Skill 后需重启后端。

Docker 镜像将仓库 `skills/` 复制到 `/app/skills`，默认路径可直接使用；修改后需重新构建后端镜像。更多来源与 Git、Nacos 配置见 [configuration.md](configuration.md#5-skill-加载源)。

## 内置 Skill

| Skill | 说明 |
| --- | --- |
| `data-query` | 按已确认的口径执行指标查询，或根据表结构生成只读 SELECT，保存结果引用，复用未截断结果进行分析、绘图或导出 |

## 后端 Skill 与外部 Agent Skill

| 来源 | 加载方 | 用途 |
| --- | --- | --- |
| `skills/` | 后端 AgentScope `SkillBox` | 指导内置聊天 Agent 使用服务端工具；由 `skill.properties` 配置来源，更新后重启后端 |
| `data-agent-cli skill-template` | 外部 Agent | 输出调用 `data-agent-cli` 的 `SKILL.md` 内容，由用户或 Agent 保存到调用方的 Skill 目录，不通过后端加载 |
| DSH 插件 | DeepSeek Harness | 注册 `data-agent-query`，从服务获取指南并发现当前可用工具 |

外部 Agent 可按 PAT 范围使用问数工具、导出未截断快照 CSV 或调用语义层维护操作。安装与权限见 [external-agent.md](external-agent.md)，内置聊天的流程及限制见 [charts.md](charts.md)。
