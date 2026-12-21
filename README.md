# Data Agent

> An LLM-powered data query agent that maps business language to data through a semantic layer.
>
> 推荐通过外部 Agent 接入使用，该接入方式目前仍在测试中，欢迎反馈问题与建议。
>
> 当前项目已支持作为 DeepSeek Harness（DSH）插件使用：直接在 DSH 插件页面安装 `@malone-talk/data-agent-dsh`，即可快速启用问数、语义维护与结果导出能力。

**Data Agent** 是一个面向业务人员的自然语言数据分析智能体：你用中文提问，它把问题理解成 SQL 或 Python 分析代码、执行查询与统计计算，并以流式对话的方式把结果与分析返回给你。它内置**语义层**，把"业务语言"映射到"数据表示"，让 LLM 真正"懂业务"。

[![Backend Docker Publish](https://github.com/MaloneTalk/DataAgent/actions/workflows/backend-image-publish.yml/badge.svg)](https://github.com/MaloneTalk/DataAgent/actions/workflows/backend-image-publish.yml)
[![Frontend Docker Publish](https://github.com/MaloneTalk/DataAgent/actions/workflows/frontend-image-publish.yml/badge.svg)](https://github.com/MaloneTalk/DataAgent/actions/workflows/frontend-image-publish.yml)
[![CLI Publish](https://github.com/MaloneTalk/DataAgent/actions/workflows/cli-dev-publish.yml/badge.svg)](https://github.com/MaloneTalk/DataAgent/actions/workflows/cli-dev-publish.yml)
[![DSH Publish](https://github.com/MaloneTalk/DataAgent/actions/workflows/dsh-publish.yml/badge.svg)](https://github.com/MaloneTalk/DataAgent/actions/workflows/dsh-publish.yml)
[![License: AGPL v3](https://img.shields.io/github/license/MaloneTalk/DataAgent)](LICENSE)
[![Ask DeepWiki](https://deepwiki.com/badge.svg)](https://deepwiki.com/MaloneTalk/DataAgent)

> **项目状态**：由于开发时间有限，项目仍在持续打磨中，部分功能与文档可能尚未完善。开发者会持续迭代，同时也非常期待社区的参与——欢迎提交 Issue 与 PR。

## 🚀 快速开始

> 完整配置、源码运行与本地构建方式见 [docs/getting-started.md](docs/getting-started.md)。

### Docker Compose 部署

无需克隆仓库，下载单文件 Compose 配置即可：

```bash
curl -fsSLO https://raw.githubusercontent.com/MaloneTalk/DataAgent/main/docker/docker-compose.yml
```

在同目录创建 `.env`；生产环境建议设置 `JWT_SECRET`。首次启动后打开前端，按页面引导创建第一个超级管理员账号。模型和 JDBC 驱动可在服务启动后通过前端「资源管理」中的页面维护，无需重启。完整配置项见 [`docker/.env.example`](docker/.env.example)，也可以直接下载示例后重命名为 `.env` 再编辑：

```bash
curl -fsSLO https://raw.githubusercontent.com/MaloneTalk/DataAgent/main/docker/.env.example
mv .env.example .env
```

或者先写入最小配置：

```bash
cat > .env <<'EOF'
JWT_SECRET=至少32字节的随机字符串
EOF
```

启动服务：

```bash
docker compose up -d
```

首次启动会拉取 `ghcr.io/malonetalk/data-agent-{mysql,backend,frontend}` 镜像（默认 `dev`），并由 MySQL 镜像在全新数据卷上初始化数据库；已有数据卷升级请按文档手动执行 `sql/migration.sql`。镜像版本可通过 `BACKEND_IMAGE_TAG`、`FRONTEND_IMAGE_TAG`、`MYSQL_IMAGE_TAG` 固定，例如 `latest` 或具体版本号。

> 产品基础功能仍在快速迭代中，因此默认拉取 `dev` 镜像；1.0.0 正式发布后，默认镜像将切换为 `latest`。

- 前端：http://localhost:3000
- 后端：http://localhost:8080
- 首次访问前端时按页面引导创建第一个超级管理员账号，之后使用该账号登录

登录后先在「资源管理 → 模型配置」中维护模型接入点和模型配置并测试连接，在「资源管理 → JDBC 驱动管理」安装所需 JDBC 驱动，再在「资源管理 → 数据源管理」接入并激活业务库（新建数据源默认禁用），在「语义管理」同步表或普通视图并维护指标口径，然后在聊天页选择模型和数据源并提问。例如：*"上个月各区域销售额是多少？请用柱状图展示。"* 权限配置见[权限说明](docs/permissions.md)，模型、数据源与语义配置见[配置文档](docs/configuration.md)与[语义层指南](docs/semantic-layer.md)。

#### DataAgent SKILL

本地 Agent 安装好 Skill 和 CLI 后，将 Data Agent 服务通过 Docker Compose 或其他方式部署在本机、内网其他机器或远程服务器上（不建议直接部署在公网），登录前端页面创建用户 PAT，即可通过本地 Agent 进行问数操作。

可将下面这段提示词发送给其他 Agent （比如 OpenCode、Codex 等等）来完成 DataAgent Skill 安装或升级：

```text
请先检查你自身的 Skill 目录中是否已有 DataAgent 问数 Skill（如 `data-query/SKILL.md`，可通过元信息中的 `author: MaloneTalk` 识别）：
1. 如果环境中没有 data-agent-cli，请先询问我是否允许执行 `npm install -g @malone-talk/data-agent-cli`，得到允许后再安装；未得到允许时等待我自行安装，不要擅自安装。
2. 执行 `data-agent-cli skill-template` 获取最新版 SKILL.md 内容（元信息包含 author 和 version）。
3. 如果已有旧版本的 `data-query/SKILL.md`，请更新现有 SKILL.md 而不是新建另一个 Skill；如果不存在，则按你自身的 Skill 目录约定（例如 Codex、Cursor、OpenCode 的对应目录）创建 `data-query/SKILL.md`。不要创建重复的 data-query Skill。
4. 保存或更新后，请按该 Skill 的说明继续使用。
```

#### DeepSeek Harness（DSH）插件

DeepSeek Harness 用户无需手动安装 CLI 或 Skill：在 DSH 的「插件」页面安装 `@malone-talk/data-agent-dsh` 并启用后，打开插件详情，点击组件行 `@malone-talk/data-agent-dsh >` 进入配置页，填写 DataAgent 服务地址和 PAT 即可；插件会自动发现问数工具、语义维护工具和 DSH 原生 Skill。插件也会注册 `dataagent_export_result`，按 `result_id` 将未截断快照导出到工作区 CSV。详细说明见 [data-agent-dsh/README.md](data-agent-dsh/README.md) 和 [外部 Agent 接入](docs/external-agent.md)。

## ✨ 特性

- **自然语言查数**：基于 LLM + ReAct 工具调用，把自然语言转为 SQL 并在目标库执行；完整有界结果保存为 `result_id`，对话只展示最多 100 行预览，全程流式输出。
- **Python 数据分析**：读取未截断 `result_id` 的完整快照，执行相关性、回归、分布检验等统计分析；结果不超过 100 行且完整文本不超过 16000 字符时完整展示，否则自动导出完整文件，仅返回摘要与下载链接。
- **多模型可切换**：内置 OpenAI 兼容接口 / Ollama / 通义 DashScope / Anthropic / Gemini 等提供商，可在前端维护接入点与模型配置、测试连接并按会话选择模型，换底座模型不影响已沉淀的业务知识。
- **多数据源与运行时 JDBC 驱动**：连接与元数据读取基于 JDBC 标准 API，内置连接模板覆盖 MySQL / PostgreSQL / Oracle / ClickHouse / SQL Server / 达梦 / OceanBase / SQLite 及自定义模板；MySQL 驱动始终内置，其他驱动可在「JDBC 驱动管理」中按 Maven 坐标安装并通过隔离类加载器加载。实际查询还受目标库方言和 SQL 授权支持范围约束。
- **同一会话多数据源**：聊天页支持多选数据源，通过 `datasourceIds` 限定范围；未选择时使用当前用户所有可访问的启用数据源，工具按 `datasource_id` 执行。

  > 内置 MySQL 驱动始终可用；其他 JDBC 驱动可在「JDBC 驱动管理」中通过前端常见驱动预设或手填 Maven 坐标安装，无需重新构建后端。连接模板由所选驱动类名自动识别，PostgreSQL 支持指定 schema；驱动目录与仓库配置见 [docs/configuration.md](docs/configuration.md#4-查询数据源)。
- **语义层**：按领域组织表、列、关系与指标口径，LLM 通过工具查找业务问题对应的数据对象。
- **普通视图分析**：表与普通视图统一同步和维护语义，展示 `TABLE` / `VIEW` 类型，并按对象及输出列分别授权。
- **数据源连接检查**：新增时测试通过后保存，支持复测已保存连接、实时查看表与视图，并直接进入该源的表语义配置，见 [数据源配置](docs/configuration.md#测试连接与查看物理对象)。
- **多表关联路径**：按已配置关系寻找带中间表、字段配对与基数的候选路径，执行前校验连接方向和目标主键，返回具体阻断原因与修改提示，见 [多表查询](docs/semantic-layer.md#多表查询操作与排障)。
- **指标公式与依赖拆解**：SQL 基础指标可绑定来源表，派生指标用 `metric.key` 组合计算；可查看指标到字段的依赖和直接使用方，同名指标需明确选择，见 [指标依赖](docs/semantic-layer.md#7-指标依赖拆解)。
- **CSV 导入分析**：将 CSV 导入独立 MySQL 托管库，自动同步语义，提供任务进度、失败恢复与删除；需先配置专用读写连接，见 [CSV 导入](docs/csv-import.md)。
- **交互图表**：根据 SQL 或 Python 结果生成柱状、折线、饼图、散点、双轴组合、堆叠柱状、横向柱状、热力和瀑布图，支持参考线、数据缩放与历史回放；聊天和报告统一使用 ECharts 6.1.0，见 [图表使用指南](docs/charts.md)。
- **会话式分析**：SSE 流式回答，会话历史可追溯、可调试。
- **角色与数据权限**：按功能权限点授权，表白名单与隐藏列黑名单同时作用于语义工具、SQL 查询和导出；会话与资产按归属隔离。
- **账号安全与初始化**：空库首次访问通过页面引导创建超级管理员；登录失败按“用户名 + IP”限流并显示剩余次数/锁定倒计时；管理员创建或重置密码的用户首次登录必须改密；改密或重置密码通过 JWT 会话版本使旧 token 立即失效。
- **资产与数据证据**：内置报表、CSV 导出与数据证据视图，记录回答涉及的 SQL、指标、Python 执行及表列来源。
- **Skill 系统**：从文件系统 / Git / Nacos 多源加载可复用的查询流程（"已验证查询模式"）。
- **MCP 配置管理（开发中）**：提供外部 MCP Server 的配置增删改查与启停状态管理；当前尚未将外部 MCP 工具接入 Agent 工具箱。
- **外部 Agent 接入**：本地 Agent 安装 CLI 与 DataAgent Skill 后，将服务通过 Docker Compose 或其他方式部署在本机、内网或远程环境（不建议部署在公网），登录前端创建用户 PAT 后即可通过本地 Agent 问数；CLI 可直接通过 npm 安装 `data-agent-cli`，并通过 `data-agent-cli skill-template` 输出可保存到 Codex、Cursor、OpenCode 等 Skill 目录的 `SKILL.md`。DeepSeek Harness 可直接从 npm 安装官方插件 `@malone-talk/data-agent-dsh`。
- **可观测性（OpenTelemetry）**：HTTP、Agent、LLM、工具与 JDBC 调用统一走 OTel trace；标准 OTLP 导出，可接入任意 OTel 后端（Jaeger / Tempo / SigNoz / Langfuse 等），仓库自带 Grafana LGTM 本地示例。

## 💡 核心设计

### 1. 通过语义层选择数据

语义层按领域组织数据。模型先了解领域，再通过工具读取有权限的表列、关系和指标，生成分析方案；当前不使用向量索引。

### 2. 数据源层：复用 JDBC 连接与元数据接口

- `SchemaReader` 使用 JDBC 元数据接口读取表、列、主键与索引提示。
- `SqlExecutionService` 编排表列授权、SQL 改写与 JOIN 校验；`SqlExecutor` 负责 JDBC 执行、结果限制和取消探活。
- Agent 工具调用业务接口；执行登记与取消通过 `ChatExecutionPort` 连接到基础设施。

目前已内置上述八种连接模板和自定义模板；JDBC 驱动由管理员运行时按 Maven 坐标解析、下载到外部驱动目录，并通过隔离类加载器加载，删除时注销 `DriverManager` 并释放类加载器。扩展内置模板类型时还需验证元数据、SQL 解析授权与分页行为；当前无 LIMIT/FETCH 的查询会追加 LIMIT 包装，不能仅凭 JDBC 驱动推断所有方言均可执行。

## 🏗️ 架构速览

```
用户 ──► 前端(Vue3) ──► POST /api/agent/chat/stream (SSE)
                            │
                            ▼
                     AgentServiceImpl (对话编排)
       ┌───────────────┴───────────────┬──────────────────┐
   LLM(可切换底座)              工具集(SQL/Schema/Python/反问/报表)      语义层 (MySQL)
                            │
                            ▼
                     目标数据源 (已配置的 JDBC 数据库)
```

- **元数据库**（存放模型配置、语义层、数据源、会话、MCP 配置等）使用 MySQL。
- **被查询的业务库**通过独立 JDBC 连接访问，驱动、方言及授权支持范围见[数据源配置](docs/configuration.md#4-查询数据源)。
- **结果与附件**按 session 分目录保存在本地，访问时检查会话、用户和来源数据权限，不自动到期或定时清理。表格导出复用完整快照，行数上限由 `analysis-results.max-rows` 配置，默认 10000；CSV 保存为同一结果的附件，不重新执行 SQL。

完整架构与请求流转见 [docs/architecture.md](docs/architecture.md)。

## 🔭 可观测性

后端基于 OpenTelemetry 统一采集 traces / metrics / logs：

- 一次对话从 HTTP 请求、agentscope 的 `invoke_agent` / `chat` / `execute_tool` 到 MyBatis / 动态数据源 SQL，共享同一条 trace。
- 日志统一区分 INFO、WARN、ERROR，关键同步操作由 `@OperationLog` 记录，异常在最终处理出口记录一次。
- 应用日志不落库，默认只写控制台；Logback 关联 traceId/spanId，日志、指标和链路可分别开启标准 OTLP/HTTP 导出。
- 仓库自带 `docker/observability/docker-compose.yml`（Grafana LGTM）作为本地示例，一条命令即可查看 trace/metrics/logs。

仓库内启动观测栈：

```bash
docker compose -f docker/observability/docker-compose.yml up -d
```

仅下载部署时，先启动主栈，再执行：

```bash
curl -fsSL https://raw.githubusercontent.com/MaloneTalk/DataAgent/main/docker/observability/docker-compose.yml -o docker-compose.observability.yml
docker compose -f docker-compose.observability.yml up -d
```

在 `.env` 中开启 `TRACING_OTLP_EXPORT_ENABLED`、`METRICS_OTLP_EXPORT_ENABLED`、`LOGS_OTLP_EXPORT_ENABLED`（配置示例见 `docker/.env.example`）并重建后端后，可访问 Grafana：http://localhost:3001（默认 `admin` / `admin`）。

详见 [docs/observability.md](docs/observability.md)。

## 📚 文档

| 文档 | 说明 |
| --- | --- |
| [docs/README.md](docs/README.md) | 文档导航索引 |
| [docs/architecture.md](docs/architecture.md) | 整体架构与请求流转 |
| [docs/getting-started.md](docs/getting-started.md) | 详细安装与启动 |
| [docs/configuration.md](docs/configuration.md) | 模型配置、JDBC 驱动、数据源连接检查、物理对象查看、Skill、MCP 配置 |
| [docs/semantic-layer.md](docs/semantic-layer.md) | 语义同步、关联路径、指标公式与依赖拆解 |
| [docs/permissions.md](docs/permissions.md) | 角色功能权限、表列数据范围与资产归属 |
| [docs/csv-import.md](docs/csv-import.md) | CSV 托管库配置、导入、恢复与删除 |
| [docs/charts.md](docs/charts.md) | SQL 结果绘图、字段映射与限制 |
| [docs/skills.md](docs/skills.md) | Skill 编写、加载路径与生效方式 |
| [docs/external-agent.md](docs/external-agent.md) | PAT、REST 工具、CLI、DSH 插件与外部 Skill |
| [data-agent-dsh/README.md](data-agent-dsh/README.md) | DeepSeek Harness 插件安装、配置与工具说明 |
| [docs/observability.md](docs/observability.md) | OpenTelemetry 链路、指标与日志 |
| [docs/contributing.md](docs/contributing.md) | 开发环境与贡献流程 |

## 🤝 贡献

由于时间关系，项目仍在持续完善中，开发者深知其中尚有诸多不完善之处，会继续努力迭代。同时也真诚欢迎社区的参与：提交 Issue 反馈问题与建议、补充文档、修复 Bug、实现新特性……任何形式的贡献都欢迎。开发规范与提交流程见 [docs/contributing.md](docs/contributing.md)。

## 💬 交流

钉钉交流群: **154405001431**（"DataAgent用户1群"）

> 部分用户可能因账号安全问题无法加入，条件允许的情况下可换账号申请。

## 📄 开源协议

本项目采用 [GNU Affero General Public License Version 3](LICENSE)（AGPLv3）开源。考虑到部分开发者对 AGPLv3 的义务存在疑问，现根据 AGPLv3 的条款，就常见使用场景明确说明如下：

**无需对外公开修改后源代码：**

- 个人学习、研究或自行使用
- 公司内部修改二开，仅在公司内网部署供内部员工使用
- 将二开后的产品分发或出售给客户（须同时向该客户提供源代码，同时客户需要继续遵守 AGPLv3）

**需要对外公开修改后源代码：**

- 通过互联网向外部用户提供服务（无论是否盈利，如 SaaS、Web 应用、API 服务等）
- 通过导入 jar 包、Maven/Gradle 依赖等方式将本项目链接或组合进其他服务，构成单一程序或衍生作品

> 其他程序仅通过 HTTP、RPC、MCP、A2A 等标准通信协议与本项目进行独立进程间通信，无需按 AGPLv3 开源。

所有贡献者均应遵守 AGPLv3 的要求。

更详细的说明请阅读 [AGPLv3 使用说明](docs/AGPLv3-NOTICE.md) 以及 [LICENSE](LICENSE)。

## 🌟 Star 历史

<a href="https://www.star-history.com/?repos=malonetalk%2Fdataagent&type=date&legend=top-left">
 <picture>
   <source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/chart?repos=malonetalk/dataagent&type=date&theme=dark&legend=top-left" />
   <source media="(prefers-color-scheme: light)" srcset="https://api.star-history.com/chart?repos=malonetalk/dataagent&type=date&legend=top-left" />
   <img alt="Star History Chart" src="https://api.star-history.com/chart?repos=malonetalk/dataagent&type=date&legend=top-left" />
 </picture>
</a>

## 🧑‍💻 贡献者名单

<a href="https://github.com/MaloneTalk/DataAgent/graphs/contributors">
  <img src="https://contrib.rocks/image?repo=MaloneTalk/DataAgent" />
</a>

---
