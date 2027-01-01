# 项目开发约束

适用于整个仓库。修改前阅读相关代码，以当前实现和用户要求为准。架构说明见 [docs/architecture.md](docs/architecture.md)，本地命令见 [docs/contributing.md](docs/contributing.md)。

## 基本原则

- 保持简单，只实现当前需要的功能。文件超过约 400 行、方法超过约 80 行时，按职责考虑拆分，避免空转发层。
- 依次优先使用 JDK、Spring 原生能力、已安装依赖，再考虑自写；优先官方 Spring Boot starter。
- 使用 Lombok 和 MapStruct 生成机械代码。多字段对象优先 Builder。
- 实体、DTO、BO、VO 之间的转换统一放在 `model.converter`：字段结构接近时使用 MapStruct 接口生成映射；字段差异较大或包含格式转换、多步对象组装时编写 Converter 类，不把转换逻辑分散在 Controller 或 Service；仅纯字段透传可直接赋值。Service 只调用转换类。
- 历史代码中仍可能存在分散在 Controller 或 Service 的转换逻辑；修改相关模块时顺手迁移到 `model.converter`，不做与当前需求无关的全量清理。
- 命名说明意图；合理使用链式写法，复杂表达式分步写。复用已有能力，避免提前抽象。
- 新增或修改方法时先判断是否可被其他调用方复用。优先查找现有实现；确有共用逻辑时提取到职责明确的 Helper 或公共工具类，避免复制。纯业务辅助放 `helper`，通用无状态逻辑放 `utils`；需要协调 Service 的逻辑仍留在业务 Impl。
- 关键业务规则、权限判断、事务、取消和异常恢复等位置必须写清注释，说明意图和限制。注释与命名共同保证可读性，不用注释掩盖过长或难懂的实现。
- Java 内部层间用 `Optional` 表达可空值；HTTP、序列化和框架边界按其契约处理。
- 优先 import 短类名；与项目类型重名时使用全限定名，JDBC 数据源统一写 `javax.sql.DataSource`。
- 不在文档中保留已删除的设计或迁移过程；配置、接口和示例必须与代码一致。
- 面向外部使用者的高层文本（Agent Prompt、CLI 指南、用户文档、工具说明等）只描述该边界实际暴露、可观察、可调用的能力与契约，不得提及隐藏的内部工具、实现细节、配置项或其他入口才有的能力。能力清单优先让使用者以实际接口返回为准，避免硬编码易过期的枚举。

## 后端分层

基础包为 `io.github.malonetalk`。

| 位置 | 职责与要求 |
| --- | --- |
| `controller` | HTTP 参数、身份与响应适配；不直接查 Mapper |
| `service.<业务域>` | **只放业务接口，不直接实现业务方法**；每个方法必须有中文 Javadoc，说明用途，尽量用 `@param` 描述参数含义、范围或身份要求，并说明有意义的返回值和副作用 |
| `service.<业务域>.impl` | 实现对应接口，负责业务校验、业务流程与事务；每个类聚焦一项业务能力 |
| `agent` / `agent.tools` | 对话编排、SDK 与工具适配；工具将业务处理交给 Service |
| `spi` | 必要的跨层契约；Agent 通过 `ChatExecutionPort` 管理执行，通过 `ExecutionHandle` 传递取消能力 |
| `infrastructure` | JDBC、进程、文件与执行注册等技术实现 |
| `mapper` | 只做最原子、简单的持久化操作：一次查询、插入、更新、删除或批量操作；不放业务校验、决策或流程 |
| `helper` | 无状态规则与辅助逻辑，不协调 Service 或基础设施 |
| `model.converter` | 字段映射、对象组装与格式转换，不查询业务服务或 Mapper |
| `properties` / `config` | 配置数据对象 / 应用装配，分别放置 |

必须保持以下依赖边界，现有 `ArchitectureTest` 已约束其中的核心规则：

- 顶层包、Service 子包、Model 子包和完整包之间均不得形成依赖循环。
- `agent` 不依赖任何 `infrastructure` 包；`infrastructure` 不依赖 `service`、`agent` 或 `mapper`。
- `helper` 不依赖 `service` 或 `infrastructure`；`model` 不依赖 `service` 或 `infrastructure`；BO 不依赖 VO。
- Service 不使用 `UserContextHolder` 或 `model.vo`，也不依赖 Agent 编排。
- 不跨包引用项目的 `*.impl` 类型，通过接口使用其他模块。

## 模型、数据库与分页

- PO / DTO / VO / BO 放在 `model.po` / `model.dto` / `model.vo` / `model.bo`。
- 传输 DTO 只承载协议裸数据：字段使用字符串、数字、布尔、数组/对象等可稳定序列化的中性类型，不直接声明业务枚举、领域对象或内部值类型；需要枚举、值对象等内部类型时放到 BO，并在 `model.converter` 中统一解析转换，非法格式返回业务错误（如 `BAD_REQUEST`），避免交给框架反序列化抛出默认异常。
- PO 继承 `BasePo`；JSON 响应 VO 实现 `BaseVo`，Controller 直接返回 VO，由 `BaseVoResponseAdvice` 统一包装。文件下载和 SSE 使用各自协议。
- 实体 Mapper 继承 `AuditableMapper<T>`，优先 MyBatis-Plus；确需复杂查询时才使用 XML。每个 Mapper 方法只完成一个持久化目的，业务校验、决策、跨 Mapper 协调和事务都放在 Service 的 Impl，不能移进 Mapper 的 default 方法或 XML。
- `AuditableMapper` 覆写 `delete(Wrapper)` 是为了兼容既有 wrapper 删除调用并保证逻辑删除触发审计填充，允许先查询主键再调用 `deleteByIds`；不要按 Mapper 原子性规则删除或改回默认实现，移除前必须评估所有 `mapper.delete(...)` 调用方并同步回归保护测试。
- 批量写入使用 MyBatis-Plus 提供的批量 API（如 `BaseMapper.insert(Collection)` / `saveBatch`），避免在循环中逐条调用 Mapper 产生多次 IO；不要为绕过审计字段填充而手写 SQL 或 XML。
- 历史代码中仍存在手写 SQL、XML 和循环逐条写入；开发新功能或修复问题需要改动相关模块时，顺手将本次实际涉及路径上的这类问题改用 MyBatis-Plus 与批量 API，不做与当前需求无关的全量清理。
- 元数据库 SQL 兼容 MySQL 5.7，不使用窗口函数、CTE 或其他 MySQL 8 专有语法。
- `sql/migration.sql` 相对 `main` 分支只允许追加，不允许修改或删除已有内容，确保已发布的迁移保持幂等可追溯。
- 数据库列表使用 MyBatis-Plus `Page/IPage` 与分页拦截器，禁止先查全表再切片。HTTP 边界通过转换器输出 `BatchQueryVo`。
- 文件附件列表和 JDBC 元数据候选列表不是数据库实体分页，按各自的数据来源处理，不照搬到普通数据库列表。

## 权限与执行上下文

- JWT / PAT 的解析、身份建立和清理留在 HTTP 认证入口。后台入口按任务身份建立上下文，Service 显式接收 `UserContextBo`、用户 ID 或 `AccessScope`。
- 固定功能权限使用 `@RequirePermission`；非 Controller 入口用 `userId` 表达式取显式参数。受保护的 HTTP 入口声明 `@RequirePermission` 或 `@LoginRequired`，公开端点在认证入口显式配置放行。
- 表列权限、SQL 授权、JOIN 校验、会话与快照归属留在对应 Service，不能用功能权限切面替代。
- Service 不读写身份 ThreadLocal。不要通过直接构造实现类、解包代理或自身调用绕过授权、事务或日志切面。
- SQL 编排归 `SqlExecutionService`；`SqlExecutor` 负责 JDBC 执行、限制与取消探活。Python 编排归 `PythonAnalysisService`，工具只负责适配。

## 结果快照与附件

- `ResultSnapshotService` 管理快照和附件生命周期；调用方通过它访问结果，不绕过它直调 FileStore。
- 快照按 session 存储，读取、导出和下载必须检查当前会话、用户与来源数据权限；不能只凭 `resultId` 读取。
- 结果文件由 `infrastructure.result` 读写，导出附件由 `ResultExportFileStore` 管理。
- **工具输出不得把完整 SQL 或完整查询结果带入模型、会话上下文。** 完整 SQL 来源及数据通过快照保存和追溯，上下文只保留 `resultId`、必要摘要和受限预览；后续分析、图表与导出通过快照引用读取，不复制完整 SQL 或数据。
- 行数和字节限制使用 `ResultSnapshotProperties`；附件格式复用已有格式定义，不重复硬编码。
- 快照不自动到期，也不增加定时清理。保留发布失败的回滚清理、临时文件清理和显式附件删除；CSV 任务有独立的恢复与清理流程。

## 日志与异常

- 应用日志不落库，走 SLF4J / Logback，默认控制台输出；OTLP 导出按配置开启。
- 新增或修改功能时必须补充必要日志：成功时在关键操作的实际完成边界记录摘要，异常时按类型在最终出口记录，确保结合 `userId`、`sessionId`、任务/资源标识和 traceId 能快速定位问题；不要在多层重复记录。
- INFO：关键操作完成、已发生的状态变化、用户主动取消。
- WARN：权限拒绝、参数或业务规则不满足、限流与可恢复降级，通常只记摘要。
- ERROR：未预期异常、数据库或文件故障、持久化与补偿失败，保留原始堆栈。取消确认失败仍是 ERROR，超时结合原因分类。
- HTTP、工具、SSE 与任务在最终异常出口调用 `ExceptionResponseMapper.logMapped()`；底层保留 cause 向上抛出，不先重复打印。
- 后端业务错误码要尽量分细：前端只根据业务错误码显示具体错误文案，宽泛的错误码无法让用户知晓具体错误信息；同类操作的不同失败原因应使用独立错误码并配套前端文案，例如删除角色时“仍被用户使用”和“仍有启用中的邀请码”应分别使用 `ROLE_REFERENCED_BY_USERS`、`ROLE_HAS_ACTIVE_INVITE_CODES`，而不是统一返回 `DATA_CONFLICT`。
- `@OperationLog` 标在需要记录的公共 Impl 方法上，只用于同步且以异常表达失败的操作。记录操作、白名单 ID、结果和耗时；事务提交后才记录完成。
- 不默认打印完整参数、返回对象、SQL、令牌或查询数据。标识字段使用 `LogValueUtils`。
- SSE、工具 `success=false`、交互挂起与后台任务在实际执行边界记录；方法返回或任务投递不等于业务成功。

## 前端

- 使用 Vue 3 + TypeScript；API 和类型放 `src/api`，页面负责展示与交互，共用状态逻辑放 composables。
- 分页复用 `usePagedList`，数据源选择复用 `useDatasourceSelection`，不要重复实现同一套列表状态。
- 对话状态与内容解析放 `chatReducer`，`useAgentChat` 负责会话和 SSE；组件消费处理后的数据。
- `ChatHeader`、`DatasourceEditDialog` 分别承担对应界面职责；图表配置通过 `chartOption.ts` 分派到 `utils/chart` 的 builder。
- `request.ts` 通过 `configureAuthHooks` 接入认证、跳转和提示，不直接依赖 localStorage、window.location 或 UI 消息组件。
- 路由和按钮权限用于界面控制，最终授权由后端完成。保持 DTO / VO 与前端类型一致，避免 `any`。

## 检查与提交

- 核心业务规则（权限与授权、SQL 改写与表列校验、快照/附件生命周期、结果导出、版本/发布判断、前端状态处理与图表配置等）的修复或行为变更必须补充或更新测试；纯文案、样式、配置、文档、机械重命名等无行为变化的改动可不新增测试。
- 改动影响现有测试假设时必须同步更新，并在完成前运行受影响模块的现有测试；仍避免扩大到无关模块。用户明确要求指定测试或 CI 时，按其要求执行。
- 可以执行与修改相关的编译、类型检查、格式检查及静态检查。不要把编译或类型检查通过描述为测试通过。
- 前端 CI 以 `.github/workflows/frontend.yml` 为准：Node 22、pnpm 11.24.0，执行 `pnpm install --frozen-lockfile`、`pnpm run lint:check`、`pnpm run format:check`、`pnpm run build`、`pnpm test`。
- 提交使用英文 Conventional Commit。用户要求提交时提交当前授权改动，不擅自 push。
- 禁止在 Commit 信息中添加 `Co-Authored-By` 标注 AI 模型；提交的代码由开发者负责，作者归属应为实际开发者。
- 不提交密钥、凭证或生成产物，保留许可证要求。

## CLI 版本与发布

非必要不修改 `data-agent-cli` 源码：合并到 `main` 的 `data-agent-cli/**` 变更会发布 npm dev 包。

- 新增需求应尽量复用 `data-agent-cli` 已有能力，不要为单一调用方在 CLI 中重复实现；只有现有能力确实无法满足且改动对 CLI 及其他调用方有共同价值时才修改源码，调用方专用逻辑留在调用方。
- 新增外部接口或工具时，尽量复用现有 `tools`（外部工具目录/调用）和 `maintenance`（语义层维护操作动态发现）能力，通过服务端动态发现暴露给客户端，避免为此修改 `data-agent-cli` 源码。
- 开发期版本必须带预发布后缀（如 `-dev`、必要时 `-rc1`）；即使需要变更版本号也必须保留后缀，禁止改成干净的 `1.x.y`。
- 禁止 agent 去掉后缀或触发正式发布：从预发布版本（如 `-dev`、`-rc1`）合并到干净版本会发布正式版，且 npm 正式版本不可覆盖，发布会挂起等待维护者在 Actions 中确认。发布与版本号递增只能由维护者操作。
- 正式发布由维护者在功能合并后手动完成，且必须是两次独立合并：
  1. release PR：`X.Y.Z-<预发布>` → `X.Y.Z`，合并后发布任务等待维护者 approve 再发布该版本；
  2. 下一版 dev bump PR：`X.Y.Z` → `X.Y.(Z+1)-dev`。
  两者不能合并为一次，否则不会出现从预发布到干净版本的变化、不会触发发布。
- agent 判断需要发布时，只提醒维护者执行上述步骤，不自行提交 release 或 next-dev bump。
- 小改动增加 `y`、大改动增加 `x` 由维护者在发布时决定，并同步更新 `package-lock.json`；不需要发布的修改可保持版本不变。
