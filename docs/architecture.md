# 架构

本文说明 Data Agent 的系统组成、一次查询请求是如何流转的，以及主要模块与对外接口。

## 1. 系统组成

| 组件 | 技术 | 职责 |
| --- | --- | --- |
| 前端 | Vue 3 + TypeScript + Vite + Element Plus + ECharts 6.1.0 | 流式聊天与图表、数据源与 CSV 导入、语义管理、资产与数据证据、系统管理、PAT 设置 |
| 后端 | Spring Boot 4.0.3（Java 17+）、AgentScope 1.0.11、MyBatis-Plus | Agent 推理、工具执行、语义层、CSV 任务、会话、权限、PAT 与外部 REST 工具、MCP 配置管理 |
| Skill 系统 | 多源加载（文件系统 / Git / Nacos / classpath） | 加载"已验证查询模式"作为可复用流程 |
| 元数据库 | MySQL | 存语义层、数据源、会话、CSV 任务、PAT 哈希、MCP 配置、报表、用户、角色与权限等；保留历史 CSV 导出供只读兼容 |
| 本地结果目录 | metadata.json、JSONL 与 CSV / XLSX / JSON | 按 session 分目录保存快照元信息、完整有界查询或 Python 结果及附件；各会话的 `charts/` 保存图表描述和源结果引用；文件记录归属与来源，不自动到期 |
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
- 指标可配置 SQL 基础口径或 `metric.key` 派生公式；`MetricDefinitionService` 解析依赖闭包并检查来源表、循环、币种和字段权限。指标「拆解」返回定义依赖，实际计算仍由 Agent 展开口径后通过 `preview_data` 执行，见 [指标依赖拆解](semantic-layer.md#7-指标依赖拆解)。
- Agent 工具链按 `get_domains` → `get_tables` → `get_table_schema`（多表场景同时查询关联路径） 递进取数：领域返回名称与描述，表返回领域、说明与已启用关系，字段返回同步后的类型、主键、索引提示与业务描述；传入 `target_tables` 时同时补齐候选路径、中间表和字段配对，并检查 JOIN 规则。
- HTTP 入口完成身份认证，固定功能权限由 `@RequirePermission` 方法切面检查；数据范围与归属仍由业务服务校验。普通用户的 SQL 在执行前按表白名单、隐藏列黑名单改写；查询和导出共用 SELECT 解析与授权路径。详细规则见 [permissions.md](permissions.md)。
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

工具调用采用显式数据源：存在多个可选数据源时，`get_domains`、`get_tables`、`get_table_schema`、`get_metric_caliber` 和 `preview_data` 必须传 `datasource_id`；只有一个数据源时可以省略。`export_table` 只接收已有结果引用，数据源从快照来源获取。`get_datasources` 用于列出本会话可用的数据源。不同数据源的同名表不能混用。数据源权限在每次工具调用时重新检查，撤权或删除后会拒绝后续操作。多数据源表示按工具调用分别查询，不会自动建立跨数据库 JOIN。

会话列表仅展示 `AGENTSCOPE_` 命名空间且已有会话内容的记录；创建接口登记归属后，空会话不会立即出现在列表。`user_session` 的标题和活跃时间在消息保存时维护，列表读取轻量索引及数据源绑定，不再逐会话反序列化 `memory_messages` 来取标题。历史、调试与删除接口使用数据库中的归属记录检查访问，不通过解析 ID 推断权限。

`ask_user` 的回复通过同一 SSE 接口的 `toolResults` 提交，每项包含 `toolCallId`、`toolName`、`output`；仅接受属于该会话的 `ask_user` 调用。流事件包括 `thinking`、`text`、`tool_call`、`tool_result`、`question`、`report`、`summary`、`error` 和 `done`。错误事件包含数字 `code`、业务 `errorCode`、失败原因 `message` 和恢复建议 `hint`；原有 `content` 保留并与 `message` 一致。`done` 标记流结束，运行时失败时也会在错误事件后发送。前端在未收到 `done` 且非主动取消时断流，会标记为 `STREAM_INTERRUPTED`，不会将部分输出当作已完成结果。

例如，查询超时的 SSE 数据为：

```json
{
  "type": "error",
  "isLast": true,
  "content": "The database query timed out.",
  "errorCode": "QUERY_TIMEOUT",
  "code": 504,
  "message": "The database query timed out.",
  "hint": "Reduce the queried time range, rows or joins and aggregate at the database before retrying."
}
```

流内 `code` 表示错误分类，不会修改已经建立的 SSE 连接的 HTTP 状态。工具失败也可转换为 `error` 事件，但 Agent 仍可能依据建议修正调用并继续执行，客户端应以 `done` 判断整轮结束。历史工具错误缺少 `code` 或 `hint` 时，回放根据已有 `errorCode` 补齐；无法识别的旧业务码保持原值，并使用内部错误的默认数字码与建议。

### 停止与取消

`executionId` 标识单次聊天执行。支持取消的客户端应为每次普通提问和反问续接生成新的非空 ID，长度不超过 64 字符；省略时由服务端生成。同一 session 同时只允许一个执行，尚未结束时再次提交会返回 `DATA_CONFLICT`。

Web 聊天生成期间显示「停止」按钮。点击后先请求 `POST /api/agent/session/{sessionId}/cancel?executionId=<本次ID>`，显示「正在取消」；等待响应后断开本地 SSE，并显示取消已确认或未确认的结果。取消接口使用 Web JWT，要求 `analysis:chat:use` 并校验会话属于当前用户。

`ChatExecutionRegistry` 取消上游流并对受跟踪的 JDBC 语句调用取消，最多等待 10 秒确认执行及数据库任务清理结束。确认成功返回 `data: { "value": true }`；执行 ID 不匹配、等待超时或清理结果无法确认时，返回 `SQL_TERMINATION_UNCONFIRMED`。此时不能推断 SQL 已停止，后台清理可能仍在进行，会话在实际执行退出前仍拒绝并发请求。关闭 SSE 本身不等于收到取消成功确认。

### 查询、Python 分析与文件导出

`preview_data` 执行一次 SELECT，将完整有界结果保存为 JSONL 快照，返回 `result_id`、最多 100 行且不超过 16000 字符的预览及基础列统计。`analysis-results.max-rows` 默认 10000 行，硬上限 50000 行。统计覆盖已保存行，结果超出快照上限时标记 `truncated=true`，总查询行数未知。

SQL 查询仅将最多 100 行、16000 字符的预览及 Result ID、行数、截断状态等摘要写入会话历史和模型上下文，完整有界结果保存到快照文件。Python 派生结果按完整展示规则返回：不超过 100 行且完整文本不超过 16000 字符时展示所有行和完整单元格；超过任一条件则自动导出完整结果文件，只返回摘要、Result ID 与下载链接，不返回部分数据冒充完整结果。后续分析、绘图或导出按 `result_id` 授权后读取文件，不能把超出展示范围的行集复制到工具 metadata、消息正文或后续工具参数中。

只显示前 100 行或因字符限制省略文本，不等于快照被截断。Python、图表、报告和导出读取结果引用中的真实数据；`truncated=true` 的快照不能作为完整输入，应按业务范围筛选或聚合后重新查询。

`ResultSnapshotService` 将引用归属、来源和文件信息写入 `.local/analysis-results/sessions/{sessionKey}/results/{result_id}/metadata.json`，行数据及附件位于同一结果目录。`sessionKey` 为原始 sessionId 的 UTF-8 SHA-256 十六进制摘要，避免会话标识中的路径字符影响存储。快照不自动到期，不再运行快照定时清理；目录通过 `analysis-results.directory` 配置。SQL/Python 工具 metadata 只保存轻量引用和必要摘要；`QueryResultService` 在当前用户和 session 范围内读取并重新授权。下载和附件删除必须显式携带 sessionId，不能仅凭 resultId 定位其他会话的数据。容器需持久化整个结果目录，多实例需共享该目录；缺少必要文件的引用返回错误，需重新查询生成新 ID。旧平铺文件仅在元信息中的 sessionId 精确匹配时兼容读取，不自动搬迁。

升级时不会自动把旧 `result_snapshot` 表中的元信息迁移为文件；若旧引用缺少对应的元信息或结果文件，需要重新查询。已有数据库 CSV 导出仍保留只读兼容，脚本不删除旧快照表或历史导出数据。

`execute_python(result_id, code, output_format?)` 在执行时按需读取已有且未截断的完整快照，注入 `data`（字典行列表）和 `columns`，包括文本预览省略的行，不重新查询数据库。脚本将计算行赋给 `result`，服务端保存新快照与 Result ID，再完整展示符合 100 行 / 16000 字符限制的结果，或自动导出完整文件；不会截断单元格或只返回前一部分计算行。stdout / stderr 不回传会话，不能通过打印数据绕过展示规则。Python 结果仍受 `analysis-results.max-rows` 和 `analysis-results.max-bytes` 存储上限限制。

可选 `output_format` 为 `csv`、`xlsx`、`json`，由服务端从本次计算结果生成附件，放在新结果的同一目录，通过 `GET /api/results/{resultId}/download?format=csv&sessionId={sessionId}` 等带格式的地址下载。此下载检查归属、导出权限及当前数据权限，文件不随 Python 临时目录清除。

显式导出和超过展示范围后的自动导出都需要 `asset:export:create`。缺少该权限时拒绝导出，不会绕过权限写文件或把超限结果截取一部分作为成功返回；应先在 Python 中聚合为可完整展示的结果，或取得所需权限后重试。

只需下载已有结果时，调用 `export_table(result_id, title)`：从本会话已有且未截断的查询或 Python 快照生成 CSV，最多 10000 行，超限拒绝；不接收 SQL 或数据源参数，不重新查询数据库，也无需编写 Python。CSV 作为同一 `result_id` 的附件保存，不分配新的导出 ID，也不写入数据库。附件文件为 `result.{format}`；直接导出另用 `export-{format}.json` 保存标题、创建时间与格式，Python 初始附件没有独立描述时使用默认标题。同一结果可以保留多种格式，列表按结果引用和格式展示；删除附件不删除快照，快照和附件均不按时间自动清理。`export_table` 和 `execute_python` 只用于内置聊天，不对 REST / CLI 暴露。参数示例见 [Python 与报告复用](charts.md#python-与报告复用)。

Python 失败同样返回完整的 `code`、`errorCode`、`message`、`hint`；`message` 保留执行诊断，`hint` 说明修正代码、缩小计算量或等待执行许可等后续动作。

| errorCode | 数字 code | 含义 |
| --- | --- | --- |
| `PYTHON_EXECUTION_FAILED` | 400 | Python 代码、输入或子进程执行失败，未发布结果 |
| `PYTHON_CAPACITY_EXCEEDED` | 429 | 并发许可已用尽，本次计算尚未开始 |
| `REQUEST_TIMEOUT` | 504 | Python 执行超过时限 |
| `REQUEST_CANCELLED` | 409 | 执行被取消或线程中断 |
| `PAYLOAD_TOO_LARGE` | 413 | 结果大小超过允许范围 |

`generate_chart` 接收结果引用、图表类型、字段映射及可选的 `options` 对象，重新授权后读取未截断的真实结果。保留原有 snake_case 顶层参数；`options` 内使用 camelCase，支持双轴组合图的 `lineFields`、热力图的 `heatmapYField`、瀑布图的 `totalField`，以及受类型约束的参考线和数据缩放。业务指标仍由 SQL / Python 计算；参考线统计按单条系列进行，瀑布图仅计算绘图偏移。

独立的图表 ID 对应 `analysis-results.directory/sessions/{sessionKey}/charts/{chartId}.json`，仅保存源 Result ID、规格和归属。会话只保存轻量图表引用；SSE 与历史 API 为前端展示临时读取源快照并组装投影行，这些展示响应不会回写会话历史或进入模型上下文。源文件缺失或无权访问时返回不可用说明。图表通过 `tool_result.toolResult.chart` 传输，聊天与报告统一使用 ECharts 6.1.0，没有独立图表 SSE 事件。

图表最多 2000 行、20 条系列，投影数据不超过 256 KiB；热力图只算一条系列，第二维类别数量不占用系列配额。报告中的结果表最多 200 行；更大的结果先在 SQL 或 Python 中聚合，明细可直接用 `export_table` 导出。报告生成时解析授权引用并展开图表、表格，成品仍保存在 `report.content` 中，与源快照文件独立保存。类型、参数和限制见 [charts.md](charts.md)。

### 数据证据

`service.provenance` 从服务端工具事件构建证据，并按 `(sessionId, answerId)` 保存到 `answer_provenance`。调用 `preview_data`、`export_table`、`get_metric_caliber` 或 `execute_python` 时会生成记录；正常结束标记 `COMPLETE`，中断或异常标记 `PARTIAL`，只进行纯文本回答时不一定有证据。

证据包含原始 SQL、实际执行 SQL、返回行数与截断标志、指标引用、Python 执行状态，以及可解析的表列来源。表列解析使用执行时的授权列快照；Python 和导出通过 `result_id` 读取服务端授权的输入，派生结果保留来源引用、计算代码及原查询时间。证据展示入口为「资产管理 → 数据证据」，分页接口为 `GET /api/agent/evidence`，可按 `sessionId`、`answerId` 过滤。普通用户只能查看本人会话的证据，超级管理员可查看全部；`analysis:session:read-all` 仅扩大会话读取范围，不授予其他用户的数据证据访问权。

## 3. 后端模块划分（按职责）

| 包 / 模块 | 说明 |
| --- | --- |
| `agent` / `agent.models` | Agent 主循环、模型工厂与提供商、外部工具调用编排；通过业务服务完成操作 |
| `agent.tools` | SQL、Python、图表、schema、指标口径、反问、报告、导出等工具适配；`@RestTool` 声明只读 REST 工具 |
| `agent.skill` | Skill 多源加载（文件 / Git / Nacos / classpath） |
| `controller` / `controller.advice` | HTTP 参数、响应与统一异常处理；对话、会话、调试、数据证据分别由独立 Controller 承接，原有 URL 保持不变 |
| `service.session` | 会话创建、历史、调试、清理与数据源绑定；列表使用 `user_session` 摘要索引，图表和报告结果的业务处理位于实现包 |
| `service.datasource` | 数据源写操作、连接检查、写锁与基础查询；权限选项由 permission 提供，语义表列视图由 semantic 提供 |
| `service.permission` | 登录、用户、角色、PAT、功能权限、数据范围和会话归属；`DatasourceOptionService` 提供可见数据源选项 |
| `service.sql` | 表列授权、JOIN 校验与 SQL 执行编排；`SqlExecutionService` 定义接口，`impl.SqlExecutionServiceImpl` 先授权再调用 JDBC 执行器 |
| `service.metric` | 指标写入、查询、依赖解析、匹配与澄清；`MetricQueryService` 处理读取，`MetricService` 处理创建、修改、删除 |
| `service.semantic` | 表列语义、合并、关系画布与同步；`SemanticMetadataQueryService` 统一提供元数据读取，`SemanticSyncDiffService` 计算差异，`SemanticSyncApplyService` 拥有事务写入边界 |
| `service.asset` | 报告、图表、表格导出、外置结果与文件下载；`ReportQueryService` 负责查询，`ReportService` 负责写入，`ReportContentService` 组装报告内容 |
| `service.provenance` | 回答证据构建、合并、存储与查询，SQL 表列来源解析 |
| `service.csv` | CSV 预览、异步导入、语义发布、恢复、删除与补偿清理；持久队列在元数据库，物理数据在独立托管库 |
| `service.mcp` / `service.tool` | MCP 配置业务与工具风险检查 |
| `service.<业务域>.impl` | 对应业务域的 `XxxServiceImpl` 实现，协调业务步骤并维护事务边界 |
| `task.csv` | `CsvImportWorker` 领取、调度 CSV 导入任务，调用 CSV 服务完成处理 |
| `spi` | `ChatExecutionPort` 提供对话执行登记、取消与结束确认契约；`ExecutionHandle` 提供取消与 JDBC 执行控制契约；`TableDeletionParticipant` 由语义、指标、权限域分别承担引用检查与元数据清理 |
| `infrastructure.datasource` | 动态连接管理、数据源类型与 `SchemaReader` JDBC 元数据读取 |
| `infrastructure.sql` / `infrastructure.execution` | `SqlExecutor` 仅负责 JDBC 执行、限流与取消探活；`ChatExecutionRegistry` 实现 `spi.ChatExecutionPort`，其执行句柄实现端口内的 `Execution` 契约 |
| `infrastructure.result` / `infrastructure.python` | 结果文件读写与清理，以及 Python 子进程、并发许可和临时目录的生命周期管理 |
| `interceptor` / `model.holder` | HTTP 鉴权、审计填充、当前用户上下文 |
| `model.po` / `model.dto` / `model.vo` / `model.bo` | 持久化、请求、响应与内部业务模型；新 PO 继承 `BasePo`，新对外 VO 实现 `BaseVo`；共享 `ToolCallContext` 位于 BO 层 |
| `model.converter` | MapStruct 与专用字段、格式转换；不查询 Mapper、不调用 Service、不作权限决策 |
| `helper` 及其业务子包 | 无状态规则与纯辅助逻辑，禁止依赖 `service.*`；需要 Service 查询或编排的组件归入对应 `service.*.impl` |
| `helper.session` | `SessionEventHelper` 分派运行时工具结果，纯 Handler 留在 helper；报告查询 Handler 位于 `service.session.impl`，消息字段映射委托 Converter |
| `utils` | 以 `XxxUtils` 命名的工具类，包括日期解析、JSON、令牌、摘要、标识符和参数断言 |
| `mapper` / `resources/mapper` | `AuditableMapper` 与 MyBatis-Plus 原子持久化操作；复杂查询和批量 SQL 按需保留 XML，遵守 MySQL 5.7 语法 |

### 依赖方向与读写边界

Controller 负责 HTTP 适配，Service 负责业务能力和事务，Mapper 负责一次持久化操作。业务服务使用内部 BO，响应转换在 HTTP 边界完成；调试接口使用项目自己的 `SessionDebugMessageVo`，保留既有消息 JSON 字段，不将 SDK 的 `Msg` 类型作为接口契约。

业务初始值、重置默认值、输入校验和多步骤编排由现有 Service Impl 决定，优先通过 MyBatis-Plus 通用接口执行；不为单个场景增加一套 CRUD 抽象。Mapper 可以保留 JOIN、批量 Upsert、行锁与条件更新，一条 SQL 中的归属和状态条件用于保证原子性，不能拆成先查询再按主键写入。条件删除直接沿用 MyBatis-Plus 原生 SQL；原生 wrapper 逻辑删除不自动填充审计字段，已知主键且需要审计的删除使用 `deleteById` / `deleteByIds`。

业务服务按业务域组织，例如 `service.mcp`、`service.metric`、`service.semantic`。每个业务包直接存放 `XxxService` 接口，其唯一的 `impl` 子包集中存放 `XxxServiceImpl` 实现；业务包内不再按查询、表、列、同步等职责嵌套 Service 子包。例如 `service.semantic.SemanticMetadataQueryService` 对应 `service.semantic.impl.SemanticMetadataQueryServiceImpl`。接口方法名表达具体业务动作，方法注释说明用途、访问范围及必要的前置条件；调用方注入接口。Spring 组件与事务注解放在实现类，事务覆盖一次完整业务操作；CSV 导入队列的调度入口位于 `task.csv`。

实现类中的复杂流程按业务步骤组织为职责明确的私有方法。可复用的业务规则放在 `helper` 的业务子包中，以 `Helper` 结尾；通用的格式、解析和计算工具放在 `utils` 中，以 `Utils` 结尾。公共方法注释说明用途、输入输出的含义，以及空值、异常或副作用等必要限制。字段映射仍由 Converter 负责，事务边界由 Service 实现维护；仅供域内实现使用的内部协作类保留在该域的 `impl` 包中。

多步骤字段映射、嵌套对象组装、集合结构转换和文本格式化放在所属领域的 Converter 中。机械字段复制优先使用 MapStruct，更新实体时明确可写字段，避免覆盖主键、审计字段或物理状态。转换器只使用调用方提供的数据；权限、资源可用性、指标选择、状态流转和持久化操作由 Service 或业务 Helper 完成。少量直接赋值无需单独增加转换器。

`SessionHistoryConverter` 还原历史轮次，`SessionEventConverter` 和 `SessionToolResultConverter` 负责 SDK 事件与项目事件结构之间的映射；报告查询仍由工具结果 Handler 完成。`ResultSnapshotConverter` 分别还原历史快照描述和内联数据行，`QueryResultService` 必须先完成授权及加载前校验，再调用数据行转换，保持结果读取边界。

`SessionChartService` 为实时事件和历史回放统一填充已授权的图表数据，调用方不引用 `impl` 内部类。`ChatTurnPreparationService` 仅接收 `ExecutionHandle` 行为契约。`PythonAnalysisService` 协调分析权限、完整快照读取、Python 进程及结果发布，工具只适配参数和异常；下载 URL 统一由 `ResultDownloadUrlUtils` 生成。

只有职责独立且有实际调用需求时才增加业务服务，避免为了缩短文件增加转发层。资源获取与释放由同一个生命周期管理对象负责：Python 执行在结果发布后关闭临时目录并归还并发许可；结果文件创建成功后才发布元数据，发布失败时清理本次新建文件。

数据源、指标、报告按实际读写职责拆分查询服务与写服务，共用现有数据库；这是代码职责分离，不引入第二套数据库或异步投影。语义表列读取统一经 `SemanticMetadataQueryService`，写入仍由对应领域服务协调原子 Mapper 操作。CSV 删除通过 `TableDeletionParticipant` 调用各领域的引用检查和清理能力，CSV 可用性通过 `service.datasource.TableAvailabilityService` 提供，避免领域之间互相注入实现类。

内部资源可见范围使用 sealed interface `AccessScope`，显式传递 `All` 或 `OwnedBy(userId)`；不会把缺失用户身份解释为全量权限。`service.permission.SessionOwnershipService` 统一决定会话读取范围并执行归属校验；证据等资产使用各自授权范围。只有在 Mapper 的可选过滤条件边界，才将已明确授权的全量范围转换成空查询参数。

聊天入口使用 `ChatCommandBo` 传递一次执行所需的数据，导出使用 `TableExportCommandBo`。有固定字段的业务数据使用明确模型；动态工具参数、SQL 结果行、JSON 扩展 metadata 仍保留其动态结构，没有为了减少 `Map` 数量而改变协议。

`UserContextHolder` 仅用于 Controller、鉴权和审计入口；Service 显式接收 `UserContextBo` 或 `AccessScope`。会话历史同时传入查看范围和访问者身份，拥有全量会话读取权限不能借用原所有者身份读取图表数据。异步会话数据源写入显式设置审计身份，不改写 ThreadLocal。

纯配置对象位于 `properties`，`config` 保留装配配置。`SchemaReader` 只读取 JDBC 元数据，CSV 表发布状态由调用它的业务服务筛选。`ResultSnapshotService` 统一快照、附件、会话归属、取消与下载生命周期；文件和目录操作集中在 `infrastructure.result`，附件写入统一由 `ResultExportFileStore` 承担。`QueryResultService` 只解析并重新授权会话结果，通用工具历史扫描由纯 Helper 完成。

旧 `entity`、`convertor` 和 `common.Result` 已移除。Controller 返回实现 `BaseVo` 的响应对象，由 `BaseVoResponseAdvice` 统一包装；列表、标量和字段校验错误保持原有 JSON 形状。 `model.bo` 不依赖 HTTP VO；业务分页返回 `IPage`，由 Controller 经 `BatchQueryConverter` 统一转换为七字段 `BatchQueryVo`。数据库列表继续使用 MyBatis-Plus 分页查询；快照附件来自本地文件、物理表候选来自 JDBC 元数据，这两类仍在内存中筛选分页，使用 `IPage` 作为结果结构不代表执行了数据库分页。

### 错误定义与组装

错误定义位于 `exception` 包，四类常量分别维护对外字段：

| 目录 | 对应字段 | 职责 |
| --- | --- | --- |
| `ErrorStatusCodes` | `code` | 复用 Spring HTTP 定义的数字状态 |
| `ErrorCode` | `errorCode` | 稳定业务标识，枚举名称保持响应与历史记录兼容 |
| `ErrorMessages` | `message` | 说明失败原因，可包含需要业务上下文填充的格式占位符 |
| `ErrorHints` | `hint` | 说明后续处理动作，同一建议可供多种错误复用 |

`ErrorType` 将四个字段组合成场景模板。例如 `RESULT_UNAVAILABLE` 与 `RESULT_LIMIT_EXCEEDED` 共用数字 `400` 和业务码 `BAD_REQUEST`，分别选择快照不可用与结果超限的原因和建议。`ErrorType.defaultFor(errorCode)` 返回与业务码同名的默认模板，供异常映射与旧错误数据补全使用。

业务代码统一通过 `BusinessErrorBuilder.forType(type)` 组装错误。`build()` 返回不可变的 `ErrorResponse`，`toException()` 返回通用 `BusinessException`，`raise()` 直接抛出该异常。每次操作创建独立 Builder；`format(...)` 用上下文参数填充默认原因和建议模板，也可以按需覆盖 `message`、`hint`，或通过 `cause` 保留底层异常用于日志诊断。底层异常的消息不会自动进入对外响应；空白原因和建议回退到模板默认值。

使用场景模板可直接表达业务失败：

```java
BusinessErrorBuilder.forType(ErrorType.RESULT_UNAVAILABLE).raise();
```

需要填充字段名时，使用相应常量组装具体原因和建议：

```java
String fieldName = "sql";
throw BusinessErrorBuilder.forType(ErrorType.TOOL_PARAMETER_MISSING)
        .format(fieldName)
        .toException();
```

HTTP、SSE 和工具出口共同使用组装后的错误描述，分别映射为响应体、流事件和模型可见的工具结果；业务异常类型统一为 `BusinessException`。


### 方法级功能授权

`AuthInterceptor` 和 `AgentAuthInterceptor` 负责 JWT/PAT 认证、建立身份和清理上下文；`/api/**` 仍要求显式声明访问策略，未声明时默认拒绝。`MethodPermissionAspect` 统一执行固定功能权限，工具调用入口将权限异常转换为结构化错误结果。非 Controller 方法通过 `@RequirePermission.userId` 从参数显式取得用户 ID，异步执行不依赖 HTTP ThreadLocal。

SQL 表列投影、会话和快照归属、业务状态及条件性权限继续保留在 Service。CSV 的导入与发布编排位于 `CsvImportExecutionServiceImpl`，Worker 在任务线程中调用其接口，避免同类私有调用绕过代理。权限切面先于事务执行；同一类内部调用不会再次经过代理，固定权限需声明在所有对外授权入口。

### 分层约束与验证

包之间不得存在依赖循环；Agent 不依赖任何 `infrastructure` 包，对话执行生命周期通过 `spi.ChatExecutionPort` 访问；Controller 不依赖 Mapper 或 SDK 消息；Mapper 不反向依赖 Service、Agent 或 Controller；Converter 不调用业务服务或持久层；业务服务不依赖 `agent`、HTTP VO 或旧 `dto` 包。

`ArchitectureTest` 使用 [ArchUnit](https://www.archunit.org/userguide/html/000_Index.html) 检查生产字节码，不启动 Spring 或外部服务。七组守护规则涵盖：顶层包、Service 子包、Model 子包和完整包四个粒度无环；Agent 不依赖 Infrastructure；Infrastructure 不依赖 Service/Agent/Mapper；Helper 不依赖 Service/Infrastructure；Model 不依赖 Infrastructure/Service 且 BO 不依赖 VO；Service 不使用 UserContextHolder/VO；项目代码禁止跨包访问 `impl` 类型。

仅运行架构守护可执行 `mvn -f data-agent-backend/pom.xml -Dtest=ArchitectureTest clean test`。类或包迁移后先清理旧编译产物，避免已删除类的字节码被纳入检查。



## 4. MCP 配置管理

后端提供 `McpServerController`（`/api/mcp-server`），用于保存外部 MCP Server 配置：

- 支持两种注册形态：
  - **STDIO 型**：保存 `command` / `args` / `env`。
  - **HTTP/SSE 型**：保存 `url` / `headers` / `queryParams`。
- `enable` / `disable` 更新配置记录的启停状态。

当前 `AgentFactory.init()` 只注册 `DataAgentTool` Bean 和 Skill；尚未读取 MCP 配置来启动进程、建立远程连接或注册外部工具。保存和启用配置不会立即扩展 Agent 能力，也未提供将 Data Agent 作为 MCP Server 对外暴露的入口。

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
| GET | `/api/agent/session/{id}/debug` | 会话调试消息，使用稳定的项目响应模型，要求调试权限 |
| GET | `/api/agent/evidence` | 按会话 / 回答筛选数据证据，支持分页 |
| GET | `/api/results/{resultId}/download?format={format}&sessionId={sessionId}` | 按结果引用下载 `csv` / `xlsx` / `json` 附件，重新检查归属及当前数据权限 |
| GET | `/api/table-exports` | 查看结果附件；`legacy=true` 查看历史数据库 CSV 导出 |
| DELETE | `/api/table-exports/results/{resultId}/{format}?sessionId={sessionId}` | 删除指定格式附件，保留结果快照 |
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

普通 JSON 响应外层使用 `code`、`errorCode`、`message`、`data`；错误响应还包含 `hint`。`code` 是 HTTP 状态对应的数字码，成功时为 `200`；`errorCode` 是稳定的业务错误标识，供客户端分支判断；`message` 说明失败原因，`hint` 提供恢复建议。Controller、鉴权拦截器及 `/agent/**` 的 HTTP 失败均遵循这一结构，HTTP 状态仍反映失败类型。字段校验错误的 `data` 保留 `{ "field": "字段名", "message": "校验原因" }` 数组，其他错误通常为 `null`。

例如，HTTP 401 的响应体为：

```json
{
  "code": 401,
  "errorCode": "UNAUTHORIZED",
  "message": "Authentication is required.",
  "hint": "Provide a valid login token or personal access token before repeating the request.",
  "data": null
}
```

Agent 工具的失败结果使用同样四个错误字段：模型可见的 `text` 是包含这些字段的 JSON 字符串，`metadata` 同时携带这些字段及 `success: false`。外部工具调用的 HTTP 200 外层表示已取得工具结果，是否业务失败仍需检查 `data.metadata.errorCode`，详见 [外部 Agent 接入](external-agent.md#直接调用-rest)。

内置 Agent 复用 SDK 的工具查找和参数校验规则，为这些可确定的校验失败补齐错误字段，并同步更新模型记忆。SDK 自身的调度等内部错误若只返回无错误标识的文本，仍保留 SDK 原格式；不能仅根据文本前缀判断是否执行失败。工具挂起继续使用 SDK 的恢复流程，不转换为错误。

`BaseVo` 实现由 `BaseVoResponseAdvice` 统一包装为 `ResultVo`。`ListVo` 的 `data` 为数组；`BooleanVo` 的 `data` 为 `{ "value": true }`。`ScalarVo` 保留会话创建的字符串及会话删除的布尔标量 `data`，兼容原有接口。分页数据包含 `page`、`pageSize`、`total`、`totalPages`、`hasPrevious`、`hasNext`、`items`；SSE 与文件下载按各自协议处理。`/api/agent/chat/stream` 在建立流之前发生的鉴权、参数或会话归属错误仍返回上述 HTTP 错误结构；进入流后的失败由 SSE `error` 事件表示。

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
| `preview_data` | 通过表列授权、指标澄清检查与 JOIN 校验后执行 SELECT；完整有界快照默认最多 10000 行，可配置至 50000 行，模型仅接收最多 100 行预览、Result ID、截断状态与基础统计；超时 30 秒；多数据源时必须传 `datasource_id` |
| `generate_chart` | 用本会话 SQL 或 Python 结果引用生成 `bar` / `line` / `pie` / `scatter` / `combo` / `stacked_bar` / `horizontal_bar` / `heatmap` / `waterfall`；可选 `options` 指定双轴指标、第二类别、累计标记、参考线与缩放；重新检查 SQL 与数据权限，结果非空且未截断；见 [charts.md](charts.md) |
| `execute_python` | 必填 `result_id` / `code`，注入未截断完整快照的 `data` / `columns`；不重新查询数据库，代码把计算行赋给 `result`；不超过 100 行且完整文本不超过 16000 字符时完整展示，否则自动导出完整文件，只返回摘要和链接；导出需要 `asset:export:create`，可选 `output_format` 为 CSV / XLSX / JSON；`python3 -I`，30 秒超时，最多 5 个并发；仅内置聊天可用 |
| `export_table` | 必填 `result_id` / `title`，为已有未截断查询或 Python 快照生成 CSV 附件，返回原 Result ID、行数和下载链接；最多 10000 行，超限报错；不接收 SQL / 数据源参数，不重新查询，仅内置聊天可用 |
| `generate_report` | 保存 Markdown 报告；`{{chart:Result ID}}` 复用图表，`{{result:Result ID}}` 插入查询或计算表，服务端解析并附来源信息，拒绝手写图表配置 |
| `ask_user` | 挂起并等待用户澄清，前端以 `toolResults` 继续会话 |
| `get_date_info` | 日期、星期、节假日、调休与日期差查询 |

JDBC 连接与元数据读取使用标准接口，但 SQL 仍受解析器、授权支持范围和目标数据库方言约束；自动追加的 LIMIT 也需要目标库支持。Python 直接运行在后端主机的子进程中，Docker 镜像安装 Python、pandas、numpy、scipy 和 openpyxl；本机运行需配置相同环境。每次 Python 分析使用单个 `result_id`，未引入多输入计算、对象存储或独立上下文引擎。

MySQL 查询连接启用服务端游标，SQL 使用 128 行 fetch 批次，避免驱动先缓存整个结果再检查字节上限；其他数据库的读取行为由各自驱动决定。下载的归属和来源授权由 `ResultSnapshotService` 编排，`ResultExportFileStore` 定位文件资源，Controller 仅负责 HTTP 响应。

## 8. 前端状态与交互边界

- `usePagedList` 统一分页、加载状态与请求失效管理，只有最新请求可以写入结果。CSV 面板保留轮询期间的当前行，关闭或卸载后停止轮询并忽略迟到响应；关系画布的关联信息与对应页一起提交。
- `useDatasourceSelection` 负责数据源选项加载和默认选择：优先保留有效指定项，其次选择激活项，最后回退到首项。页面负责路由同步、筛选重置和弹窗状态。
- `useAgentChat` 负责会话生命周期、SSE 和取消等副作用；纯函数 `chatReducer` 合并事件并准备摘要、图表及下载附件。流式消息与历史消息共用展示模型，`ChatMessage.vue` 只负责 Markdown 渲染和交互。
- `DataSource.vue` 管理列表及操作，`DatasourceEditDialog.vue` 管理编辑表单、校验与保存。每次打开创建独立表单状态。
- `api/request.ts` 通过 `configureAuthHooks` 接收凭证读取、登录失效、权限变更和消息提示回调；`main.ts` 负责装配 Pinia、浏览器跳转及 Element Plus 提示。Axios 与 SSE 共用凭证和错误处理入口。
