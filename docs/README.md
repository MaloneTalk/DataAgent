# Data Agent 文档导航

欢迎阅读 Data Agent 文档。本文档集按"从入门到深入"组织，建议第一次接触本项目从 [getting-started.md](getting-started.md) 开始。

## 必读顺序

| # | 文档 | 适合谁看 | 内容 |
| --- | --- | --- | --- |
| 1 | [getting-started.md](getting-started.md) | 想跑起来的人 | 环境准备、建库、启动前后端、第一次提问 |
| 2 | [architecture.md](architecture.md) | 想理解系统的人 | 系统组成、会话协议、请求流转、数据证据、模块划分与 API |
| 3 | [configuration.md](configuration.md) | 要部署/接入的人 | LLM、元数据库、数据源连接测试与物理对象查看、Skill、MCP 配置 |
| 4 | [semantic-layer.md](semantic-layer.md) | 要维护业务知识的人 | 表与视图、业务唯一键、JOIN 路径与拦截提示、指标公式与依赖拆解、API 示例 |
| 5 | [skills.md](skills.md) | 要扩展 Agent 能力的人 | Skill 编写、工作目录、加载与生效方式 |
| 6 | [external-agent.md](external-agent.md) | 要接入外部 Agent 的人 | PAT、`/agent/**` REST、CLI、Skill 安装与使用 |
| 7 | [observability.md](observability.md) | 要观测/排障的人 | OpenTelemetry trace/metrics/logs、配置开关、任意 OTLP 后端（Grafana LGTM 示例） |
| 8 | [permissions.md](permissions.md) | 要配置权限的人 | 权限点、角色授权、数据范围与资产归属 |
| 9 | [csv-import.md](csv-import.md) | 要导入文件的人 | CSV 导入库配置、字段类型、任务恢复与权限 |
| 10 | [charts.md](charts.md) | 要用图表分析数据的人 | 图表提问、SQL 结果快照、工具参数、限制与排障 |

## 按任务查找

- **部署与配置**：[快速开始](getting-started.md) → [配置](configuration.md) → [权限](permissions.md)。
- **分析 CSV 文件**：[CSV 导入](csv-import.md) → [语义层](semantic-layer.md) → [图表](charts.md)。
- **查询已有数据库视图**：[表与普通视图](semantic-layer.md#表与普通视图) → [视图授权](permissions.md#普通视图)。
- **连接业务库并检查对象**：[测试连接与查看物理对象](configuration.md#测试连接与查看物理对象) → [同步机制](semantic-layer.md#3-同步机制)。
- **做多表分析或排查 JOIN 被拒绝**：[多表查询操作与排障](semantic-layer.md#多表查询操作与排障)。
- **组合销售额、订单数等派生指标**：[指标依赖拆解](semantic-layer.md#7-指标依赖拆解) → [指标定义与依赖权限](permissions.md#指标定义与依赖)。
- **接入外部 Agent**：[REST、PAT 与 CLI](external-agent.md)；外部 Skill 与后端 Skill 的区别见 [Skill 指南](skills.md)。

## 贡献相关

| 文档 | 说明 |
| --- | --- |
| [contributing.md](contributing.md) | 开发环境搭建、分支与 PR 流程、代码规范、提交信息约定、CI |

## 仓库布局

```
DataAgent/
├── README.md                 # 仓库首页（本仓库根目录）
├── LICENSE                   # AGPL-3.0
├── AGENTS.md                 # 后端工程原则（代码规范的总纲）
├── data-agent-backend/       # Spring Boot 后端
├── data-agent-frontend/      # Vue 3 + TS + Vite 前端
├── data-agent-cli/           # 外部 Agent 使用的 npm CLI
├── data-agent-skill/         # 可复制到外部 Agent 的 Skill
├── docker/                   # Docker Compose（含 observability/ 观测栈）
├── skills/                   # Skill 目录（内置 + 自定义，启动时加载）
├── sql/                      # 主文件 data_source.sql + 迁移文件 migration.sql
└── docs/                     # 本文档集
```
