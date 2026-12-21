# 文档导航

第一次使用从[快速开始](getting-started.md)读起。开发前阅读根目录的[项目约束](../AGENTS.md)。

| 你要做什么 | 文档 |
| --- | --- |
| 部署或升级服务、完成首次提问 | [快速开始](getting-started.md) |
| 配置模型、JDBC 驱动、数据源、Skill 与 MCP | [配置](configuration.md) |
| 理解分层、会话、快照与请求流程 | [架构](architecture.md) |
| 复制角色、配置权限与表列范围、查看变更日志 | [权限](permissions.md) |
| 导入 CSV、恢复或删除任务 | [CSV 导入](csv-import.md) |
| 维护表列语义、JOIN 关系与指标，按口径查询 | [语义层](semantic-layer.md) |
| 生成图表、查看结果或排查限制 | [图表](charts.md) |
| 使用 PAT、REST、CLI 或 DSH 插件接入外部 Agent | [外部 Agent](external-agent.md) |
| 安装和配置 DeepSeek Harness 插件 | [DSH 插件](../data-agent-dsh/README.md) |
| 编写和加载 Skill | [Skill](skills.md) |
| 查看日志或接入 OpenTelemetry | [可观测性](observability.md) |
| 本地检查、CI 与提交 | [开发与提交](contributing.md) |
| 了解前端结构与命令 | [前端说明](../data-agent-frontend/README.md) |

代码目录：`data-agent-backend` 为后端，`data-agent-frontend` 为前端，`data-agent-cli` 为 CLI，`data-agent-dsh` 为 DeepSeek Harness 插件；`skills` 为后端 Skill，外部 Agent Skill 模板由 `data-agent-cli skill-template` 输出。数据库脚本在 `sql`，容器部署配置在 `docker`。
