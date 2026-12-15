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
2. 使用 `get_domains`、`get_tables` 选择数据域和表或普通视图
3. 指标场景先用 `get_metric_caliber` 核对口径，已知标识时传 `metric_key`，名称或别名查找用 `hint`。若返回 `requiresClarification=true`，调用 `ask_user` 请用户选择，再按选定 key 重读到 `RESOLVED`
4. 使用 `get_table_schema` 获取字段；多表场景传 `target_tables` 同时查询候选路径，只采用 `ALLOWED` 方案，再读取其他参与表和中间表的字段
5. 多数据源时在上述语义工具及 `preview_data` 中显式传入 `datasource_id`
6. 用 `preview_data` 执行只读 SELECT，会话历史只保存最多 100 行预览与 Result ID、摘要，完整有界结果只存快照文件；快照默认最多 10000 行，可通过 `analysis-results.max-rows` 调整，硬上限 50000 行
7. 检查 `truncated`，只有未截断结果才能作为 Python、图表、报告或导出的完整输入；预览省略不等于快照被截断。需要图表时，用返回的 Result ID 调用 `generate_chart`

## 注意事项

- `execute_python` 必填 `result_id`、`code`，按需读取完整快照为 `data`、`columns`，再将计算行赋给 `result`；结果不超过 100 行且完整文本不超过 16000 字符时完整展示，不截单元格，否则自动导出完整文件，仅返回摘要和下载链接
- 自动导出同样要求 `asset:export:create`；缺少权限时应缩小计算结果或取得权限，不能越权导出，也不能截取一部分当完整结果返回。不要用 `print` 把数据带入会话
- `export_table` 必填 `result_id`、`title`，直接将本会话未截断结果导出为 CSV；行数上限由 `analysis-results.max-rows` 控制，默认 10000 行，不重新查询
- Python 的可选 `output_format` 用于导出本次计算结果；只下载已有结果时直接用 `export_table`。导出和 Python 只用于内置聊天，不对 REST / CLI 暴露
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
| `data-query` | 根据表结构生成 SELECT，预览查询并保存结果引用，复用未截断结果进行分析、绘图或导出 |

## 后端 Skill 与外部 Agent Skill

| 目录 | 加载方 | 用途 |
| --- | --- | --- |
| `skills/` | 后端 AgentScope `SkillBox` | 指导内置聊天 Agent 使用服务端工具；由 `skill.properties` 配置来源，更新后重启后端 |
| `data-agent-cli skill-template` | 外部 Agent | 输出调用 `data-agent-cli` 的 `SKILL.md` 内容，由用户或 Agent 保存到调用方的 Skill 目录，不通过后端加载 |

两者用途独立。外部 Agent 使用工具目录暴露的只读工具，并可通过 CLI 按 `result_id` 导出未截断快照 CSV；不能通过外部接口使用仅限内置聊天的能力。安装与权限见 [external-agent.md](external-agent.md)，内置聊天的流程及限制见 [charts.md](charts.md)。
