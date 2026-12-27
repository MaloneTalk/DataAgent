# 架构

Data Agent 用自然语言查询业务数据库，并将查询结果用于 Python 分析、图表和报告。前端负责交互，后端负责权限、业务规则和执行，完整结果保存在会话独立的文件目录中。

## 1. 系统组成

| 部分 | 职责 |
| --- | --- |
| Vue 3 / TypeScript 前端 | 聊天、模型与 JDBC 驱动、数据源与 CSV、语义与指标、资产和权限管理 |
| Spring Boot / AgentScope 后端 | 对话编排、工具调用、业务服务与授权 |
| MySQL 元数据库 | 用户、角色、数据源配置、语义、会话、任务、报告及数据证据 |
| JDBC 查询数据源 | 实际承载业务数据；按 Maven 坐标运行时安装驱动，默认通过配置内置 MySQL 驱动，支持配置多个内置驱动 |
| JDBC 驱动目录 | 保存 Maven 解析下载的驱动及依赖 jar，供隔离类加载器加载 |
| 本地结果目录 | 按会话保存 SQL/Python 快照、图表描述和导出附件 |
| CSV 托管库 | 可选的独立 MySQL 库，用专用写连接导入，用分析连接查询 |
| CLI / 外部 Skill | 按 PAT 范围发现并调用问数工具、导出结果或维护语义层，由外部 Agent 自行编排 |
| DSH 插件 | DeepSeek Harness bundle，提供配置页、动态工具/Skill、语义维护审批和快照导出 |

后端根包为 `io.github.malonetalk`，使用 Java 17，默认端口 `8080`。启动和部署见[快速开始](getting-started.md)。

## 2. 一次查询请求的流转

以下流程以 Web 聊天为例。外部 Agent 使用 [PAT 接口](external-agent.md#2-接口与令牌范围)，由调用方管理会话和推理流程。

1. HTTP 入口解析 JWT，建立当前用户身份。
2. Controller 校验请求，将用户和会话信息显式传给 Service。
3. Agent 根据问题读取语义、指标和表结构，再调用工具。
4. 业务服务检查功能权限、表列范围、会话归属和 JOIN 规则。
5. JDBC 执行查询；结果服务保存完整有界快照，工具返回受限预览和结果引用。
6. Agent 继续分析或生成回答，前端通过 SSE 展示事件；会话和数据证据在收尾阶段保存。

固定功能权限用 AOP，表列授权和业务状态检查放在 Service。完整规则见[权限说明](permissions.md)。

### 会话与数据源协议

新建会话时先调用 `GET /api/model-config/available`，从可用模型中选择一个。向 `POST /api/agent/session` 提交 `{ "modelConfigId": 1 }`（用所选模型配置 ID 替换 `1`）。响应的 `data` 是会话 ID，在 `POST /api/agent/chat/stream` 的 `sessionId` 中原样传入。

```json
{
  "sessionId": "<创建会话返回的 ID>",
  "executionId": "request-7b1a92d4",
  "message": "上个月各区域销售额是多少？",
  "datasourceIds": [1, 2]
}
```

- 聊天页顶部可多选数据源，最多 20 个；未选择时使用当前用户全部可访问的启用数据源。生成回答或等待反问回复期间不能切换。
- 普通提问会解析并保存本轮数据源范围。反问续接沿用会话已绑定范围并重新校验权限，不允许借续接请求切换范围。
- 多数据源时工具通过 `datasource_id` 指定目标；`get_datasources` 返回会话允许使用的数据源。多数据源不表示可以跨库 JOIN。
- `ask_user` 的回复通过 `toolResults` 提交，仅接受该会话中真实的反问调用。
- 会话访问以数据库归属记录为准，不根据 ID 前缀推断权限。会话列表读取 `user_session` 摘要索引，仅显示已有内容的会话。

SSE 包含思考、文本、工具、反问、报告、错误和结束事件。`done` 表示流已结束，可能出现在 `error` 之后，不能单凭它判断业务成功。非主动取消且未收到 `done` 的断流会在前端标记为 `STREAM_INTERRUPTED`。

### 停止与取消

每轮执行使用独立的 `executionId`；同一 session 同时只允许一个执行。客户端点击停止后调用：

```text
POST /api/agent/session/{sessionId}/cancel?executionId={executionId}
```

Agent 通过 `spi.ChatExecutionPort` 管理执行生命周期，`ChatExecutionRegistry` 实现登记、取消和结束确认。`ExecutionHandle` 为工具提供取消检查和 JDBC 查询跟踪。

取消最多等待 10 秒确认执行及数据库任务退出。无法确认时返回 `SQL_TERMINATION_UNCONFIRMED`，旧执行仍未退出时不能开启同会话的新执行。关闭 SSE 连接仅表示客户端请求取消，不代表数据库已经停止。

### 查询、Python 分析与文件导出

`preview_data` 执行只读 SELECT，超时 30 秒。模型最多接收 100 行、16000 字符的预览；完整有界结果以 `result_id` 引用。存储上限由 `analysis-results.max-rows` 和 `max-bytes` 控制，默认 10000 行、64 MiB，行数配置最大为 50000。

快照目录为：

```text
analysis-results.directory/
└── sessions/{sessionId 的 SHA-256}/
    ├── results/{resultId}/
    │   ├── metadata.json
    │   ├── rows.jsonl
    │   └── result.csv / result.xlsx / result.json
    └── charts/{chartId}.json
```

快照没有有效期，也没有定时清理任务。读取和下载必须同时指定 session 与结果引用，并检查用户归属及当前数据权限；不能用另一会话的 Result ID 读取数据。容器需持久化整个结果目录，多实例需要共享该目录。

各服务的职责如下：

| 组件 | 职责 |
| --- | --- |
| `MetricQueryService` | 按数据源原子更新名称、别名和 key 索引，最多缓存 16 个数据源，每个只保留最新版。旧事务按自身快照检索，不覆盖新版。增删指标、检索字段或收录条件变化时在写事务内更新 `datasource.metric_search_version`，命中项按当前权限校验 |
| `MetricClarificationService` | 按用户和会话保存候选、原问题与整轮命中的摘要、已读版本。重读按当前权限复核完整命中。候选或口径变化时整轮作废，重查期间仍拦截数据操作。无法恢复或重查超限时仅允许用户显式取消本轮 |
| `MetricExecutionService` | 校验指标定义与已读版本，编译查询并复用查询预览与快照流程 |
| `QueryPreviewService` | 查询预览、结果快照发布与工具结果组装 |
| `SqlExecutionService` | SQL 表列授权、JOIN 校验及 JDBC 执行编排 |
| `QueryResultService` | 在当前用户和会话范围内解析结果引用，并重新授权 |
| `ResultSnapshotService` | 快照与附件的保存、归属、取消校验、读取及下载定位 |
| `PythonAnalysisService` | 读取已授权快照、执行 Python、发布派生结果与附件 |
| `TableExportService` | 将完整快照导出为 CSV 附件，管理导出列表 |
| `infrastructure.result.*FileStore` | 本地文件和目录操作；导出文件统一由 `ResultExportFileStore` 管理 |

后续 Python、图表、报告和导出使用快照中的真实数据。`truncated=true` 的结果不能作为完整输入，应先筛选或聚合再查询。预览省略部分行不等于快照截断。

Python 结果可完整放入 100 行、16000 字符时直接展示；超出时导出完整文件并返回摘要及下载链接。显式或自动导出都需要导出权限。`export_table` 直接把已有完整快照转为 CSV，行数上限同 `analysis-results.max-rows`，不重新执行 SQL。

下载地址为 `GET /api/results/{resultId}/download?format=csv&sessionId={sessionId}`。删除附件只删除指定格式文件，保留快照。图表保存源结果引用与绘图规格，展示时重新授权并读取投影行；完整数据不复制进模型上下文。报告是展开结果表和图表后保存的成品。用法见[图表与结果复用](charts.md)。

### 数据证据

`service.provenance` 按 `(sessionId, answerId)` 保存 SQL、指标、Python、导出及可解析的表列来源。证据使用执行时的授权列范围；正常结束标记 `COMPLETE`，中断或异常标记 `PARTIAL`。普通用户只能查看本人会话的证据，超级管理员可查看全部；会话 `read-all` 权限不会扩大数据证据的访问范围。

## 3. 后端模块划分（按职责）

| 包 | 职责 |
| --- | --- |
| `controller` | HTTP 参数、显式身份、DTO/VO 转换与响应 |
| `agent` | 对话、Agent 装配、Skill 和薄工具适配器 |
| `service.<业务域>` | 业务接口，方法注释说明用途与边界 |
| `service.<业务域>.impl` | 业务实现、校验、跨 Mapper 协调与事务 |
| `mapper` | 原子查询和写入，使用 MyBatis-Plus |
| `model.po/dto/bo/vo` | 持久化对象、请求、内部业务模型、响应模型 |
| `model.converter` | MapStruct 映射和复杂对象组装 |
| `spi` | 执行生命周期、取消句柄等跨层契约 |
| `infrastructure` | JDBC、文件、子进程、连接池等技术实现 |
| `helper` / `utils` | 纯辅助规则和通用工具，不编排业务服务 |
| `properties` | 被各层读取的纯配置对象 |
| `config` / `aop` / `interceptor` | 装配、方法切面和 HTTP 入口处理 |
| `task.csv` | CSV 任务调度、身份建立、执行及补偿出口 |

业务域按会话、数据源、权限、SQL、语义、指标、资产、证据、CSV、MCP 和工具职责划分。

### 依赖方向与读写边界

- Service 保持接口与 Impl 分离；调用方依赖接口，不跨包引用 `impl`。
- Agent 不依赖 infrastructure；执行管理使用 SPI，工具业务使用 Service。
- Infrastructure 不依赖 Service、Agent、Mapper；Helper 不依赖 Service 或 Infrastructure；Model 不依赖业务与基础设施实现。
- Service 使用 `UserContextBo` / `AccessScope` 等显式参数，不读取 `UserContextHolder`，不返回 HTTP VO。
- Controller 返回 `BaseVo` 实现，`BaseVoResponseAdvice` 统一包装。分页响应通过 `BatchQueryConverter` 转换为 `BatchQueryVo`。
- 数据库列表使用 MyBatis-Plus 的 `IPage/Page` 和分页拦截器，在数据库分页。文件附件列表与 JDBC 物理对象候选没有数据库分页来源，当前是加载后分页。

### 错误定义与组装

错误包含数字 `code`、业务 `errorCode`、原因 `message` 和处理建议 `hint`。`ErrorType` 定义场景模板，`BusinessErrorBuilder` 组装，`BusinessException` 携带错误描述和原始 cause。HTTP、SSE 和工具出口通过 `ExceptionResponseMapper` 统一映射。错误响应的 `data` 通常为空；字段校验失败携带字段错误列表，登录失败携带剩余尝试次数与锁定秒数。

同一 HTTP 状态可对应多个业务错误，例如工具参数缺失和类型不符分别使用 `TOOL_PARAMETER_MISSING` 和 `TOOL_PARAMETER_INVALID`。外部工具调用还要区分 HTTP 错误和工具结果中的错误，见[响应示例](external-agent.md#判断工具调用是否成功)。

业务代码抛出明确错误，不先记录再向上抛出。最终处理出口只记录一次异常；操作摘要和日志级别见[日志说明](observability.md)。

### 方法级功能授权

`AuthInterceptor` / `AgentAuthInterceptor` 解析 JWT/PAT、建立身份并清理入口上下文。`AuthInterceptor` 还会校验 JWT 会话版本、账号状态和强制改密标记，仅放行标注 `allowWhenPasswordChangeRequired` 的登录接口豁免项。`@RequirePermission` 由方法切面检查固定权限，先于业务事务执行；非 Controller 方法必须从可信参数显式取得用户 ID。

受保护的外部接口先由 `AgentAuthInterceptor` 校验客户端版本与 PAT，`@RequirePatScope` 分别限制问数和语义层维护入口。`AgentToolInvoker` 通过 `@CliTool` 发现问数工具，`CliOperationRegistry` 注册 `@CliOperation` 标记的维护操作。调用保留 Spring 代理，继续执行功能权限检查。

表列权限、SQL 改写、会话与快照归属、条件性导出权限留在对应 Service。CSV Worker 通过独立的 `CsvImportExecutionService` Bean 执行业务，工具注册保留 Spring 代理，确保调用经过权限切面。

### 分层约束与验证

`ArchitectureTest` 固化以下规则：四个粒度的包依赖无环；Controller 不依赖 Mapper/PO/Infrastructure；Agent 不依赖 Infrastructure；Infrastructure 不依赖 Service/Agent/Mapper；Helper 不依赖 Service/Infrastructure；Model 不依赖 Service/Infrastructure 且 BO 不依赖 VO；Service 不使用 UserContextHolder/VO/Agent，域顶层只放接口；Task 不依赖 Mapper，`@Scheduled` 只放在 Task；禁止跨包引用项目的 `impl` 类型。

日常修改遵循根目录 [AGENTS.md](../AGENTS.md)，检查命令见[贡献指南](contributing.md)。

### 第三方登录绑定

- 本地账号保持主身份；`third_party_auth_provider` 保存管理员配置的平台（`adapter` 区分 `STANDARD_OAUTH2` / `WECOM`），`sys_user_identity` 保存逻辑删除的绑定关系。第三方账号只能绑定已有本地账号，未绑定账号不能直接登录；绑定事务锁定平台配置行检查唯一性。
- `ThirdPartyAuthController` 处理平台列表、授权跳转、回调、一次性交换码换 JWT、绑定与解绑；回调统一重定向到前端认证结果页（默认 `/oauth/callback`），通过 `result=login|bound|error` 传回结果，由前端决定跳转聊天页、绑定页或展示错误，前端再调用 `/api/auth/oauth/exchange` 获取 JWT。state 与一次性交换码由 `ThirdPartyAuthStateStore` 在单实例内存中保存，flowId 通过 `HttpOnly + SameSite=Lax` Cookie 绑定；第三方 access token 不持久化。
- 适配器契约位于 `spi.identity`：`ThirdPartyAuthAdapter`、`ThirdPartyAuthAdapterRegistry` 和 `ThirdPartyAuthSettingKeys`。`StandardOAuth2Adapter` 处理标准授权码与 userinfo，`WeComAuthAdapter` 处理企业微信 Web 登录、企业 access_token 缓存和 `auth/getuserinfo`；后续 CAS、SAML 可新增适配器实现而不改核心绑定流程。公共 OAuth 入口使用 `RateLimitService` 限流。
- 配置、平台模板和错误码见[配置](configuration.md)。

## 4. MCP 配置管理

`/api/mcp-server` 保存 STDIO 或 HTTP/SSE Server 配置及启停状态。目前仅提供配置管理，Agent 装配不连接这些 Server 或注册其工具。对外工具接入使用[REST、PAT 与 CLI](external-agent.md)。

### 模型配置管理

`/api/model-endpoint` 保存管理员维护的 Provider 与 `baseUrl` 接入点白名单；`/api/model-config/shared` 保存全局模型配置；`/api/model-config/mine` 保存当前用户的私有模型配置，私有配置只能引用启用的接入点且不能自定义 `baseUrl`。`/api/model-config/available` 返回当前用户创建会话可选的模型。

会话在 `POST /api/agent/session` 创建时通过 `modelConfigId` 绑定模型配置，用户会话表保存该引用，之后不提供切换模型接口。对话开始前同步校验绑定配置及接入点仍可用；模型工厂契约位于 `spi.model`，Provider 实现位于 `agent.models`，全局模型管理权限为 `sys:model:read/update/set-status`，私有配置按 `owner_user_id` 隔离。

## 5. API 概览（常用端点）

| 接口 | 用途 |
| --- | --- |
| `/api/auth/*` | JWT 登录与限流、首次初始化超级管理员、公开邀请码注册、第三方登录绑定（标准 OAuth2 / 企业微信）、本人资料/改密及 PAT 管理 |
| `/api/agent/session*` | 会话创建、历史、取消与删除 |
| `/api/model-config*`、`/api/model-endpoint*` | 模型配置、接入点和可用模型查询 |
| `/api/version` | 后端运行版本 |
| `/api/agent/chat/stream` | 流式对话 |
| `/api/agent/evidence` | 数据证据 |
| `/api/datasource*` | 数据源、连接检查与对象查看 |
| `/api/jdbc-driver*` | JDBC 驱动安装、候选驱动类确认、查询与删除 |
| `/api/results/{resultId}/download` | 带 session 的结果附件下载 |
| `/api/domains`、`/api/semantic/tables*`、`/api/metric*` | 数据领域、表列、逻辑关系及指标定义与依赖 |
| `/api/csv-imports*` | CSV 导入与任务管理 |
| `/api/reports*`、`/api/table-exports*` | 报告和导出附件管理 |
| `/api/sys/*` | 用户、角色、邀请码、功能权限、角色变更日志与第三方登录平台配置 |
| `/agent/tools`、`/agent/tools/{name}`、`/agent/health` | PAT + `User-Agent` 客户端版本外部工具入口（指标确认通过 `confirm_metric_choice` 工具提供） |
| `/agent/maintenance/operations`、`/agent/maintenance/operations/{name}` | 使用语义层维护范围的 PAT 发现、查看和调用维护操作 |
| `/agent/results/{resultId}/export` | PAT + `User-Agent` 客户端版本导出已有未截断快照 CSV |
| `/agent/public/**` | 公开客户端指南片段、按 `User-Agent` 返回的最低版本与能力列表 |

具体参数以 Controller / DTO 为准，使用说明分别见[配置](configuration.md)、[权限](permissions.md)、[CSV](csv-import.md)和[外部接入](external-agent.md)。

## 6. 可观测性（OpenTelemetry）

日志使用 SLF4J / Logback，不落业务数据库，默认只输出终端。可选 OTLP 导出 traces、metrics、logs。HTTP、Agent、LLM、工具与 JDBC 使用 OTel 上下文关联；CSV 后台任务使用任务及批次 ID 定位。配置和 INFO/WARN/ERROR 规则见[可观测性](observability.md)。

## 7. Agent 内置工具

| 工具 | 用途 |
| --- | --- |
| `get_datasources` | 列出会话可用数据源 |
| `get_domains` / `get_tables` / `get_table_schema` | 读取授权语义、表列及关系路径 |
| `get_metric_caliber` | 分页浏览指标、检索 key 和同表维度，有歧义时要求用户澄清 |
| `query_metrics` | 核对已读版本，使用 JSqlParser AST 编译聚合查询，支持维度、过滤、分桶、同比和月环比，保存执行口径与查询快照 |
| `preview_data` | 执行已授权 SELECT，保存快照并返回有界预览 |
| `execute_python` | 基于一个完整快照计算，保存派生结果，按需生成附件 |
| `generate_chart` | 用结果引用生成图表规格和展示数据 |
| `export_table` | 从完整快照生成 CSV 附件 |
| `generate_report` | 保存报告，解析 `{{chart:图表ID}}` 和 `{{result:结果ID}}` 引用 |
| `ask_user` | 挂起执行并等待用户回答 |
| `get_date_info` | 查询日期、节假日与日期差 |

Python 使用后端主机子进程，默认命令为 `python3`，30 秒超时，最多 5 个并发。`execute_python` 和 `export_table` 仅用于内置聊天。工具只负责适配，查询、Python 和导出编排分别由对应 Service 完成。

## 8. 前端状态与交互边界

- `stores/locale.ts` 管理语言偏好，`src/i18n/` 提供简体中文和英文消息及 Element Plus 语言映射。
- `usePagedList` 处理分页、加载状态和过期请求；`useDatasourceSelection` 处理通用数据源选择。
- `useAgentChat` 管理 SSE、会话与取消；纯函数 `chatReducer` 合并事件并准备消息展示数据。
- `ChatHeader` 管理聊天顶部操作和数据源多选；`ChatMessage` 展示消息，图表配置按类型拆分到 `utils/chart/`。
- `DataSource.vue` 管理数据源列表，`DatasourceEditDialog.vue` 管理编辑表单，`JdbcDriverManage.vue` 管理 JDBC 驱动；左侧「资源管理」聚合模型配置、数据源和 JDBC 驱动入口。
- `request.ts` 通过 `configureAuthHooks` 接收认证和提示回调，由 `main.ts` 装配浏览器、Pinia 和 Element Plus；Axios 与 SSE 共用错误处理。
- `LoginView` 在密码登录与第三方平台选择视图间切换；`OAuthCallbackView` 用一次性交换码换取登录态；`BindingsView` 管理本人第三方账号绑定；`ThirdPartyAuthManage` 与 `ProviderFormDialog` 管理第三方登录平台配置及模板。
