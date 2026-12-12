# 架构

本文说明 Data Agent 的系统组成、一次查询请求是如何流转的，以及主要模块与对外接口。

## 1. 系统组成

| 组件 | 技术 | 职责 |
| --- | --- | --- |
| 前端 | Vue 3 + TypeScript + Vite + Element Plus + ECharts | 流式聊天与图表、数据源与 CSV 导入、语义管理、资产与数据证据、系统管理、PAT 设置 |
| 后端 | Spring Boot 4.0.3（Java 17+）、AgentScope 1.0.11、MyBatis-Plus | Agent 推理、工具执行、语义层、CSV 任务、会话、权限、PAT 与外部 REST 工具、MCP 配置管理 |
| Skill 系统 | 多源加载（文件系统 / Git / Nacos / classpath） | 加载"已验证查询模式"作为可复用流程 |
| 元数据库 | MySQL | 存语义层、数据源、会话、结果快照元数据、CSV 任务、PAT 哈希、MCP 配置、报表、用户、角色与权限等 |
| 本地结果目录 | JSONL 与 CSV / XLSX / JSON | 保存完整查询与 Python 结果及导出文件；由元数据表关联归属、来源和 TTL |
| 查询数据源 | JDBC 关系型数据库 | 用户真正要查的业务库，由 Agent 动态连接；默认内置 MySQL 驱动，其他类型需添加驱动并验证 SQL 方言 |
| CSV 托管库（可选） | 独立 MySQL 数据库 | 保存 CSV 导入表，分析使用只读连接，导入使用专用写连接；不复用元数据库 |
| 外部 CLI / Skill | `data-agent-cli` / `data-agent-skill` | 外部 Agent 用 PAT 调用只读 REST 工具，自行推理和编排 |

> 后端根包名为 `io.github.malonetalk`，应用名 `data-agent-management`，默认端口 `8080`。

## 2. 一次查询请求的流转

```
┌─────────┐   ① 提问(SSE)    ┌──────────────┐
│ 前端     │ ───────────────► │ AgentController│  POST /api/agent/chat/stream
└─────────┘                  └──────┬───────┘
                                    │ ② 进入 ReAct 循环
                                    ▼
                          ┌──────────────────┐
                          │   AgentService    │
                          │  (LLM + 工具调用)  │
                          └──┬─────┬─────┬────┘
               ③ 取语义层    │     │     │ ④ 执行 SQL
                   (MySQL)  │     │     ▼
                            ▼     │  ┌──────────────┐
                   get_domains/  │  │ 目标数据源     │
                   get_tables/   │  │(JDBC 兼容数据库)│
                   get_table_    │  └──────────────┘
                   schema        │
                            │     │ 反问用户(ask_user)
                            ▼     ▼
                    ⑤ 流式返回 (Server-Sent-Event) ─────► 前端逐字渲染
```

要点：

- 前端通过 `POST /api/agent/chat/stream` 以 **SSE（Server-Sent Events）** 接收流式回答。
- 新会话先调用 `POST /api/agent/session`，服务端登记用户归属并返回 `AGENTSCOPE_<userId>_<UUID>` 格式的 ID；SSE 必须使用该 ID。客户端生成的随机 ID 不会自动登记为本人会话。
- 后端 `AgentService` 维护一个 **ReAct 循环**：LLM 决定调用哪个工具 → 工具执行 → 结果回灌 → LLM 继续，直到给出最终答案。
- 工具执行 SQL 时，连接到用户在「数据源管理」中配置的目标库，而非元数据库。
- 语义层（域/表/列/关系/指标口径）在需要时从元数据库按需读取，用于把自然语言映射到物理表与字段，并校正指标口径。
- 指标的计算方式、结果类型、单位、倍率和币种随 `get_metric_caliber` 一起提供给 Agent。后端在保存时校验并归一化这些属性，由 Agent 按口径生成 SQL 和解释结果；SQL 执行器不自动应用倍率、换汇或改写快照与比率计算。
- 指标可配置 SQL 基础口径或 `metric.key` 派生公式；`MetricDefinitionService` 解析依赖闭包并检查来源表、循环、币种和字段权限。指标「拆解」返回定义依赖，实际计算仍由 Agent 展开口径后通过 `execute_sql` 执行，见 [指标依赖拆解](semantic-layer.md#7-指标依赖拆解)。
- Agent 工具链按 `get_domains` → `get_tables` → `get_table_schema`（多表场景同时查询关联路径） 递进取数：领域返回名称与描述，表返回领域、说明与已启用关系，字段返回同步后的类型、主键、索引提示与业务描述；传入 `target_tables` 时同时补齐候选路径、中间表和字段配对，并检查 JOIN 规则。
- 权限由 HTTP 入口和敏感工具分别检查。普通用户的 SQL 在执行前按表白名单、隐藏列黑名单改写；查询和导出共用 SELECT 解析与授权路径。详细规则见 [permissions.md](permissions.md)。
- `SqlJoinValidationService` 在授权后校验原始 JOIN 的启用关系、基数方向、完整配对及目标物理主键；不满足时返回原因与 `Hint`，查询和导出均不会执行。

### 会话与数据源协议

`POST /api/agent/session` 无需请求体，成功响应的 `data` 是会话 ID 字符串。随后发送：

```json
{
  "sessionId": "AGENTSCOPE_1_<服务端返回的UUID>",
  "executionId": "request-7b1a92d4",
  "message": "上个月各区域销售额是多少？",
  "datasourceIds": [1, 2]
}
```

`datasourceIds` 为本会话允许使用的数据源列表；普通提问省略或传空数组时，使用当前用户所有可访问的启用数据源。服务端按当前表授权解析并保存到 `session_datasource`，一行一个数据源；每次普通提问可以更新该范围。提交 `toolResults` 续接反问时，服务端使用该会话已保存的范围并重新检查权限，不使用续接请求中的 `datasourceIds` 切换数据源。

Web 聊天页没有数据源选择控件，普通提问使用默认范围；管理页切换数据源不会改变聊天范围。自定义客户端可在普通提问中传入 `datasourceIds` 限定范围，后续普通提问需要继续限定时应再次传入。

工具调用采用显式数据源：存在多个可选数据源时，`get_domains`、`get_tables`、`get_table_schema`、`get_metric_caliber`、`execute_sql` 和 `export_table` 必须传 `datasource_id`；只有一个数据源时可以省略。`get_datasources` 用于列出本会话可用的数据源。不同数据源的同名表不能混用。数据源权限在每次工具调用时重新检查，撤权或删除后会拒绝后续操作。多数据源表示按工具调用分别查询，不会自动建立跨数据库 JOIN。

会话列表仅展示 `AGENTSCOPE_` 命名空间且已有会话内容的记录；创建接口登记归属后，空会话不会立即出现在列表。`user_session` 的标题和活跃时间在消息保存时维护，列表读取轻量索引及数据源绑定，不再逐会话反序列化 `memory_messages` 来取标题。历史、调试与删除接口使用数据库中的归属记录检查访问，不通过解析 ID 推断权限。

`ask_user` 的回复通过同一 SSE 接口的 `toolResults` 提交，每项包含 `toolCallId`、`toolName`、`output`；仅接受属于该会话的 `ask_user` 调用。流事件包括 `thinking`、`text`、`tool_call`、`tool_result`、`question`、`report`、`summary`、`error` 和 `done`。错误事件包含 `errorCode`；`done` 标记流结束，业务失败时也会在错误事件后发送。前端在未收到 `done` 且非主动取消时断流，会标记为 `STREAM_INTERRUPTED`，不会将部分输出当作已完成结果。

### 停止与取消

`executionId` 标识单次聊天执行。支持取消的客户端应为每次普通提问和反问续接生成新的非空 ID，长度不超过 64 字符；省略时由服务端生成。同一 session 同时只允许一个执行，尚未结束时再次提交会返回 `DATA_CONFLICT`。

Web 聊天生成期间显示「停止」按钮。点击后先请求 `POST /api/agent/session/{sessionId}/cancel?executionId=<本次ID>`，显示「正在取消」；等待响应后断开本地 SSE，并显示取消已确认或未确认的结果。取消接口使用 Web JWT，要求 `analysis:chat:use` 并校验会话属于当前用户。

`ChatExecutionService` 取消上游流并对受跟踪的 JDBC 语句调用取消，最多等待 10 秒确认执行及数据库任务清理结束。确认成功返回 `data: { "value": true }`；执行 ID 不匹配、等待超时或清理结果无法确认时，返回 `SQL_TERMINATION_UNCONFIRMED`。此时不能推断 SQL 已停止，后台清理可能仍在进行，会话在实际执行退出前仍拒绝并发请求。关闭 SSE 本身不等于收到取消成功确认。

### 查询、Python 分析与文件导出

`execute_sql` 在服务端执行一次查询，将完整结果保存为 JSONL 文件，并向模型返回 `result_id`、最多 50 行且不超过 16000 字符的预览及基础列统计。默认最多保存 10000 行，可通过 `analysis-results.max-rows` 调整，硬上限为 50000；统计范围是已保存行，触及上限时总查询行数标为未知。省略预览行不影响 Python 读取完整结果，实际被截断的快照不能当成全量结果继续分析。

`ResultSnapshotService` 用 `result_snapshot` 保存引用归属、来源、文件信息与 TTL，默认文件目录为 `.local/analysis-results`、保留 24 小时。SQL/Python 工具 metadata 只保存轻量引用和必要摘要；`QueryResultService` 统一读取并重新授权，兼容历史消息里的内联快照。启动前需执行 `sql/migration.sql`，创建结果元数据表并补齐 `user_session` 的标题、活跃时间及索引。容器需持久化结果目录，多实例需共享该目录；过期引用返回错误，重新查询生成新 ID。

`execute_python(result_id, code, output_format?)` 读取单个结果的完整 `data` 与 `columns`，将 `result` 保存为新的外置结果，同样只返回有限预览。`output_format` 可选 `csv`、`xlsx`、`json`，由服务端从真实计算结果生成文件并提供 `GET /api/results/{resultId}/download`；文件下载检查归属、导出权限及当前数据权限。导出文件不随 Python 临时目录清除，前端复用带鉴权的下载操作。`export_table` 保留原有按 SQL 导出 10000 行 CSV 并存入数据库的行为。

`generate_chart` 仍只接收结果引用、图表类型和字段映射，重新授权后读取真实数据。图表最多 2000 行，报告中的结果表最多 200 行；更大的明细先用 SQL/Python 聚合或导出文件。图表通过 `tool_result.toolResult.chart` 传输，由前端 ECharts 展示，并随会话支持历史回放；没有独立图表 SSE 事件。类型、参数和限制见 [charts.md](charts.md)。

### 数据证据

`agent.provenance` 从服务端工具事件构建证据，并按 `(sessionId, answerId)` 保存到 `answer_provenance`。调用 `execute_sql`、`export_table`、`get_metric_caliber` 或 `execute_python` 时会生成记录；正常结束标记 `COMPLETE`，中断或异常标记 `PARTIAL`，只进行纯文本回答时不一定有证据。

证据包含原始 SQL、实际执行 SQL、返回行数与截断标志、指标引用、Python 执行状态，以及可解析的表列来源。表列解析使用执行时的授权列快照；Python 通过 `result_id` 读取服务端注入的快照，派生结果保留来源引用、计算代码及原查询时间。证据展示入口为「资产管理 → 数据证据」，分页接口为 `GET /api/agent/evidence`，可按 `sessionId`、`answerId` 过滤。

## 3. 后端模块划分（按职责）

| 包 / 模块 | 说明 |
| --- | --- |
| `agent` | Agent 主循环、会话、数据源连接管理、模型工厂与提供商 |
| `agent.models` | LLM 提供商抽象：OpenAI / Ollama / DashScope / Anthropic |
| `agent.tools` | 工具集：SQL、Python、图表、schema、域/表/视图、指标口径、反问、报表、CSV 导出、日期；`@RestTool` 声明只读 REST 工具 |
| `agent.skill` | Skill 多源加载（文件/Git/Nacos/classpath） |
| `agent.provenance` | 回答证据构建与合并（`AnswerProvenanceBuilder`）、存储与查询、SQL 表列来源解析 |
| `controller` | HTTP 接口：Agent、数据源、域、语义层、报表、MCP Server、用户管理、角色权限 |
| `service` | 数据源连接检查、用户角色、功能与数据权限、SQL 授权与 JOIN 校验、指标定义依赖与澄清、资产服务；`SqlQueryScope` 与 `SqlExpressionInspector` 检查 SQL 作用域和表达式 |
| `service.semantic` | 语义层 CRUD、同步、关系、合并；`SemanticSyncDiffService` 计算差异，`SemanticSyncApplyService` 事务写入，`RelationWorkspaceService` 组装关系画布，`JoinPathService` 寻找有界候选路径 |
| `service.csv` | CSV 预览、异步导入、语义发布、恢复、删除与补偿清理；持久队列在元数据库，物理数据在独立托管库 |
| `interceptor` / `model.holder` | JWT 与权限拦截、审计填充、当前用户上下文 |
| `model.po` / `model.dto` / `model.vo` / `model.bo` | 持久化、请求、响应与内部业务模型；PO 继承 `BasePo`，对外 VO 实现 `BaseVo` |
| `model.converter` / `convertor` | MapStruct 与专用转换：数据源、指标提示、JDBC 元数据和 CSV、会话历史、证据等 |
| `mapper` / `resources/mapper` | MyBatis-Plus 持久层与审计填充；复杂 SQL 按需使用 XML |

## 4. MCP 配置管理

后端提供 `McpServerController`（`/api/mcp-server`），用于保存外部 MCP Server 配置：

- 支持两种注册形态：
  - **STDIO 型**：保存 `command` / `args` / `env`。
  - **HTTP/SSE 型**：保存 `url` / `headers` / `queryParams`。
- `enable` / `disable` 更新配置记录的启停状态。

当前 `AgentService.init()` 只注册 `DataAgentTool` Bean 和 Skill；尚未读取 MCP 配置来启动进程、建立远程连接或注册外部工具。保存和启用配置不会立即扩展 Agent 能力，也未提供将 Data Agent 作为 MCP Server 对外暴露的入口。

## 5. API 概览（常用端点）

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/api/auth/login` | 登录，返回 JWT token |
| GET | `/api/auth/me` | 本人资料、角色与有效权限 |
| GET/POST/DELETE | `/api/auth/pats[/...]` | 本人 PAT 列表、创建与吊销，需要访问令牌管理权限 |
| POST | `/api/agent/session` | 创建本人会话，返回服务端分配的 ID |
| POST | `/api/agent/chat/stream` | 发起一次流式对话（SSE） |
| POST | `/api/agent/session/{sessionId}/cancel?executionId=...` | 取消本人的指定聊天执行，等待任务清理确认 |
| GET | `/api/agent/sessions` | 列出会话 |
| GET | `/api/agent/session/{id}/history` | 会话历史 |
| DELETE | `/api/agent/session/{id}` | 清除会话 |
| DELETE | `/api/agent/session` | 清空全部会话，要求独立权限 |
| GET | `/api/agent/session/{id}/debug` | 原始会话消息，要求调试权限 |
| GET | `/api/agent/evidence` | 按会话 / 回答筛选数据证据，支持分页 |
| GET | `/api/results/{resultId}/download` | 下载本人 Python 结果导出的 CSV / XLSX / JSON 文件，重新检查数据权限 |
| GET | `/api/sys/permissions` | 权限点目录 |
| GET/POST/PUT/DELETE | `/api/sys/user[/...]` | 用户增删改查、重置密码 |
| GET/POST/PUT/DELETE | `/api/sys/role[/...]` | 角色增删改查、表级白名单、列级黑名单 |
| GET/POST/PUT/DELETE | `/api/mcp-server[/...]` | MCP Server 配置增删改查与状态启停 |
| REST | `/api/csv-imports[/...]` | CSV 预览、确认、状态、同步重试与删除，见 [csv-import.md](csv-import.md) |
| GET | `/agent/health`、`/agent/tools` | PAT 鉴权检查与只读工具目录；不使用 Web JWT |
| POST | `/agent/tools/{name}` | PAT 调用指定只读工具，见 [external-agent.md](external-agent.md) |
| POST | `/agent/metric-choice` | 确认用户选择的指标，同一 session 按 key 重读口径后继续查询 |
| POST | `/api/datasource/test`、`/api/datasource/{id}/test` | 分别测试临时配置与已保存配置，见 [连接检查](configuration.md#测试连接与查看物理对象) |
| GET | `/api/datasource/{id}/physical-tables` | 实时查看数据库表和普通视图，不写入语义缓存 |
| GET | `/api/metric/{id}/dependencies` | 指标定义依赖节点、边、直接使用方与闭包版本 |
| REST | `/api/datasource`、`/api/domains`、`/api/semantic/*`、`/api/metric`、`/api/reports`、`/api/table-exports` | 数据源、域、语义层、指标口径、报表与表格导出 |

> 前端导航包含「AI 智能分析」「数据源管理」「语义管理」「资产管理」「系统管理」。「语义管理」包含数据领域、表语义、指标口径与逻辑外键；「资产管理」包含报告管理、表格导出与数据证据（`/asset/evidence`）；「系统管理」包含用户管理与角色管理。入口和按钮按权限显示。

普通 JSON 响应外层使用 `code`、`errorCode`、`message`、`data`。`BaseVo` 实现由 `BaseVoResponseAdvice` 统一包装为 `ResultVo`。`ListVo` 的 `data` 为数组；`BooleanVo` 的 `data` 为 `{ "value": true }`。分页数据包含 `page`、`pageSize`、`total`、`totalPages`、`hasPrevious`、`hasNext`、`items`；SSE 与文件下载按各自协议处理。

更完整的字段与请求/响应结构见后端 `controller`、`model.dto` 和 `model.vo` 包源码。

## 6. 可观测性（OpenTelemetry）

后端通过 OpenTelemetry 把一次请求的完整链路串起来：

```
HTTP server span
  └─ invoke_agent
       ├─ chat <model>          # LLM 调用
       ├─ execute_tool <name>   # 工具调用
       │    └─ db.* span        # MyBatis / 动态数据源 SQL
       └─ ...
```

- **同一 traceId**：入口把 OTel context 种入 Reactor context，agentscope 的 `TelemetryTracer` 在异步线程继续沿用，HTTP、Agent、LLM、工具与 SQL 共享一条 trace。
- **JDBC span**：主库与动态数据源都用 `JdbcTelemetry` 包装，SQL 调用产出 `db.*` span；Hikari 池指标通过解包仍可用。
- **日志与指标**：Logback `OTEL` appender 让日志携带 trace/span；Micrometer 指标经 OTLP 导出。
- **默认行为**：只写终端，trace/metrics/logs 导出默认关闭，由环境变量控制。
- **后端无关**：导出是标准 OTLP/HTTP，可对接 Jaeger、Tempo、SigNoz、Uptrace、Honeycomb、Langfuse 等任意 OTel 后端；仓库内的 Grafana LGTM 只是本地示例。

本地查看与配置说明见 [observability.md](observability.md)。

## 7. Agent 内置工具

| 工具 | 用途与边界 |
| --- | --- |
| `get_datasources` | 列出本会话允许使用的数据源；多数据源时先调用它 |
| `get_domains` / `get_tables` / `get_table_schema` | 读取指定数据源的领域、表与字段语义，按当前用户的数据范围过滤；`get_table_schema` 可传 `target_tables` 同时查询关联路径；多数据源时必须传 `datasource_id` |
| `get_metric_caliber` | 按 `metric_key` 精确查询或 `hint` 名称 / 别名检索指标，返回业务属性和完整依赖口径；歧义需澄清；多数据源时必须传 `datasource_id` |
| `execute_sql` | 执行通过表列授权、指标澄清检查与 JOIN 校验的 SELECT；保存默认最多 10000 行的外置结果（可配置至 50000），仅向模型返回最多 50 行预览和基础统计；超时 30 秒；多数据源时必须传 `datasource_id` |
| `generate_chart` | 用本会话 SQL 或 Python 结果引用生成柱状图、折线图、饼图或散点图；重新检查 SQL 与数据权限，结果非空且未截断，最多 20 条系列；见 [charts.md](charts.md) |
| `execute_python` | 接收单个 `result_id`，服务端完整注入 `data`（字典行列表）和 `columns`；代码将计算结果赋给 `result`（字典行列表），返回新 Result ID 和精简预览；可选 `output_format` 导出 CSV / XLSX / JSON；`python3 -I`，30 秒超时，最多 5 个并发 |
| `export_table` | 授权后导出 CSV；最多 10000 行，超限报错，查询超时 120 秒；多数据源时必须传 `datasource_id` |
| `generate_report` | 保存 Markdown 报告；`{{chart:Result ID}}` 复用图表，`{{result:Result ID}}` 插入查询或计算表，服务端解析并附来源信息，拒绝手写图表配置 |
| `ask_user` | 挂起并等待用户澄清，前端以 `toolResults` 继续会话 |
| `get_date_info` | 日期、星期、节假日、调休与日期差查询 |

JDBC 连接与元数据读取使用标准接口，但 SQL 仍受解析器、授权支持范围和目标数据库方言约束；自动追加的 LIMIT 也需要目标库支持。Python 直接运行在后端主机的子进程中，Docker 镜像安装 Python、pandas、numpy、scipy 和 openpyxl；本机运行需配置相同环境。当前结果分析使用单个 `result_id`，未引入多输入计算、对象存储或独立上下文引擎。

MySQL 查询连接启用服务端游标，SQL 使用 128 行 fetch 批次，避免驱动先缓存整个结果再检查字节上限；其他数据库的读取行为由各自驱动决定。下载的归属和来源授权统一由 `QueryResultService` 编排，Controller 仅负责文件响应。
