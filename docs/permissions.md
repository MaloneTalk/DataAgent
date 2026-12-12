# 权限点与角色授权

系统通过用户的单个角色授予业务能力，通过数据源下的表白名单、隐藏列黑名单限制数据范围，并通过会话归属隔离报告、导出和数据证据。只有同时满足相关检查的操作才会执行。

## 配置角色

超级管理员进入「系统管理 → 角色管理」：

1. 在「功能权限」中勾选能力并保存。
2. 在「数据范围」中选择数据源、允许访问的表和需要隐藏的列。
3. 在用户管理中给用户分配角色。

普通角色只能获得代码中已经定义的权限点；权限点编码没有通配符或继承语义。未勾选的能力默认拒绝。用户未分配角色时，仅能使用登录、查看本人资料和修改本人密码等基础接口。超级管理员由 `sys_user.is_super_admin` 识别，角色 ID 不代表管理员身份。

数据源下没有授权表时，分析用户不能使用该数据源；新增表默认不可访问。隐藏列采用黑名单，因此已授权表的新增列默认可见。授权、撤权和角色调整在后续请求、后续敏感工具调用中重新读取，JWT 不保存权限快照。已经开始执行的单次操作不会被强制中断。

功能权限按业务动作拆分；查看权限不会自动包含创建、删除、导出和调试权限。页面只展示有查看权限的模块。修改表语义等管理动作也必须落在已授权的表列范围内。领域和指标等业务定义由各自的功能权限控制。

常用能力组合：

| 用途 | 所需权限 |
| --- | --- |
| 智能问数 | `analysis:chat:use`、`data:schema:read`、`analysis:sql:execute`，以及目标表授权 |
| 查阅会话 | `analysis:session:read` |
| 查看数据证据 | `asset:evidence:read`；读取他人会话范围还需 `analysis:session:read-all` |
| 查询指标口径 | `semantic:metric:read` |
| 查看指标拆解 | `semantic:metric:read`，以及整个依赖涉及的表列授权；前端编辑时选择来源表另需 `semantic:table:read` |
| 测试已保存数据源 / 查看实时物理对象 | `data:datasource:update`；页面入口还需 `data:datasource:read` |
| 生成聊天图表 | 沿用智能问数权限；绘图时重新检查 `analysis:sql:execute` 与当前数据范围，没有独立图表权限点 |
| Python 分析 | `analysis:python:execute` |
| 上传并导入 CSV | `data:datasource:read`、`data:csv:import`、`semantic:table:sync`；分析导入结果仍需目标表授权 |
| 删除 CSV 导入 | `data:csv:delete`；同时检查任务访问范围及指标、关系引用 |
| 管理本人 PAT | `access:pat:manage`；令牌不额外授予任何工具或数据权限 |
| 保存报告 | `asset:report:generate` |
| 查看报告列表 | `asset:report:read` |
| 创建导出 | `asset:export:create`、`analysis:sql:execute` |
| 下载导出 | `asset:export:read`、`asset:export:download` |

Python 计算结果超过 100 行或完整文本超过 16000 字符时会自动导出完整文件，该分支同样需要 `asset:export:create`。仅有 `analysis:python:execute` 不授予导出能力；缺少导出权限时返回错误，不越权写入附件，也不截取部分结果作为完整结果返回。

查看全部会话需要额外的 `analysis:session:read-all`，它不会授予删除他人会话的权限。清空全部会话需要 `analysis:session:delete-all`。报告、导出默认只允许访问本人会话下的资源；超级管理员保留全量访问。

`analysis:session:read` 可独立打开聊天页面查阅历史，无需聊天使用权限。输入框和新建会话只对拥有 `analysis:chat:use` 的用户显示；当前聊天页没有数据源选择控件，默认范围见 [会话协议](architecture.md#会话与数据源协议)。会话删除、报告和数据证据各自检查对应权限。前端收到撤权响应后刷新权限，并强制重新经过当前页面的路由守卫。

仅角色授权管理（`sys:role:grant`，包括功能权限与表列数据范围配置）限超级管理员，其余权限点均可授予普通角色。角色分配由 `sys:user:assign-role` 控制，创建用户时指定非零角色也需要该权限；表结构同步与物理状态刷新由 `semantic:table:sync` 控制，Python 执行由 `analysis:python:execute` 控制。未授权仍默认拒绝。普通角色不能修改超级管理员账号。

`semantic:table:sync` 包含全数据源的结构读取与同步；Python 在后端主机启动本机子进程。这两个权限应仅授予可信角色，授权后不会额外检查超级管理员身份。

## 后端执行规则

### 数据源连接检查

新增数据源和 `POST /api/datasource/test` 要求 `data:datasource:create`。对已保存数据源的 `POST /api/datasource/{id}/test` 与 `GET /api/datasource/{id}/physical-tables` 要求 `data:datasource:update`；实时对象列表使用数据库连接账号可见的元数据，不按分析用户的表白名单过滤，因此该权限应交给数据源维护人员。它不提供数据查询或同步授权，后续同步仍需 `semantic:table:sync`，分析仍检查表列范围。接口和状态含义见 [数据源配置](configuration.md#测试连接与查看物理对象)。

### 普通视图

数据库中的普通视图与表共用同步、语义管理和表列授权。进入「表语义 → 同步表或视图」选择对象，语义列表、关系工作台、权限配置和数据证据会显示对象类型。权限配置使用 `GET /api/datasource/{id}/objects` 获取已同步的对象名和类型；CSV 数据源只开放已就绪的导入表。

视图不要求物理主键或索引，字段来自视图的输出列。同步保留人工维护的描述、领域、粒度和可见性；对象或字段缺失时保留语义记录并标记缺失，重建后需完整同步恢复。元数据读取失败会中止操作；数据库账号权限变化也可能使对象从元数据中消失，因此缺失不一定表示已经删除。

普通角色必须单独获得视图授权，底表授权和隐藏列规则不会自动传递到视图输出列。查询、导出和 Agent 结构工具执行同一套表列授权；访问视图不会自动获得底表访问权限。连接账号也必须具有数据库要求的视图查询及元数据读取权限。当前仅支持所选数据源范围内的普通视图，可在表语义中配置业务唯一键。

### 业务唯一键

业务唯一键沿用表语义的功能权限与表列数据范围，不增加独立权限点。配置方式见 [语义层](semantic-layer.md#业务唯一键)。

- 管理列表读取要求 `semantic:table:read` 和目标表授权；修改、清空及重置要求 `semantic:table:update`。修改键时，原键和新键涉及的所有字段都必须在当前用户的数据范围内；重置也会清空键，因此同样检查原键全部字段。
- 前端编辑候选字段还需要 `semantic:column:read`。缺少该权限、字段加载失败或无权读取完整原键时，业务键控件不可编辑；提交其他表语义时省略键字段，保留原配置。
- 管理列表不会只返回组合键中的可见部分：任一键字段被隐藏时，`businessKeyColumns` 和 `businessKeyInvalidReason` 都返回 `null`。用户可以继续修改其他表语义，但不能修改或重置包含未授权字段的键。
- Agent 的 `get_tables` 沿用 `data:schema:read`。任一键字段被隐藏、对 AI 不可见或物理缺失时，整组业务键返回 `[]`，不会把剩余字段误当成唯一键。普通视图的键按视图自身输出列的授权检查。

### 指标定义与依赖

`GET /api/metric/{id}/dependencies` 沿用 `semantic:metric:read`，并检查完整依赖闭包的来源表及所有引用字段，包括度量、过滤和时间字段。任一引用未授权时拒绝拆解，不返回不完整的依赖图；`usedBy` 只返回当前用户可读取的直接使用方。新增或修改绑定来源表的定义，也会检查引用表列是否已授权。

受限用户查看 SQL 指标的拆解图前须绑定来源表，否则后端无法校验字段权限。指标列表查看权限不能替代依赖字段授权。前端「来源表」选择框还需 `semantic:table:read`，候选仅显示已同步、物理存在且对 AI 可见的对象。

Agent 的 `get_metric_caliber` 在确认和重读口径时重新检查当前定义与数据范围。同名指标冲突需实际用户明确选择；在澄清完成并重新取得 `RESOLVED` 前，SQL、Python、图表、报告和导出都会被阻止。不能依靠改传另一个 key 解除阻塞，见 [指标精确查询与澄清](semantic-layer.md#指标精确查询与澄清)。

### 权限检查与 SQL 授权

`PermissionEnum` 定义权限目录。HTTP 接口、敏感工具和公共业务方法通过 `@RequirePermission` 声明固定功能权限，由方法级 AOP 调用 `PermissionService` 校验。JWT/PAT 解析、用户身份建立与请求结束清理由 HTTP 认证拦截器负责；表列权限、SQL 改写、资源归属和条件性业务校验仍由对应 Service 执行。

Controller 上的权限声明使用认证入口建立的当前用户。Service、Agent 和异步入口必须用 `userId` 显式指定身份来源，例如 `@RequirePermission(value = ANALYSIS_SQL_EXECUTE, userId = "#userId")`；表达式只读取可信方法参数，必须返回正整数用户 ID。切面按此 ID 重读有效账号及当前权限，不能回退到 HTTP ThreadLocal。Service 接口继续定义业务契约，权限声明和实现在 `impl` 方法上；权限校验先于业务事务。

权限异常沿用 HTTP/SSE 异常出口。工具调用入口通过 `ToolExceptionMapper` 将授权失败转换为原有的工具错误文本和 metadata，业务方法中的挂起、取消和其他错误处理保持原有协议。工具注册从原始类型读取方法定义，实际调用保留 Spring 代理，避免 SDK 扫描代理生成类时丢失工具注解。

CSV Worker 仍负责调度、领取任务、加载提交人身份、审计上下文和失败补偿；领取后通过独立的 `CsvImportExecutionService` Bean 执行导入及发布，在任务线程中检查导入和语义同步权限。清理与补偿不受撤权阻断。Python 只有实际需要导出时才检查导出权限，指标澄清只有匹配待确认状态时才检查相应权限；这些条件性校验保留在业务分支中。

所有 `/api/**` 业务接口必须显式声明 `@RequirePermission`，本人基础接口使用 `@LoginRequired`。登录接口单独放行。未声明策略的接口默认拒绝，即使是超级管理员也不能通过该接口。方法注解覆盖类注解，多权限默认要求全部满足；共享的数据源摘要接口显式声明 `anyOf = true`，允许具备任一相关页面权限的用户访问，结果仍按表授权过滤。

Agent 工具通过可信的 `ToolCallContext.userId` 检查当前权限，不依赖请求线程的 ThreadLocal。敏感工具执行前查询数据库，异步请求切换和请求完成时清理上下文。客户端只能提交属于该会话的 `ask_user` 响应，不能伪造 SQL、Python 或报告生成结果。

普通用户的 SQL 会把每个物理表替换成只投影可见列的派生表。因此 `SELECT *`、JOIN、子查询和 UNION 都不能读到隐藏列。显式引用隐藏列时拒绝执行，包括 WHERE、ORDER BY、GROUP BY 和 HAVING。跨库引用、CTE、不支持的 FROM 结构、未列入安全名单的函数均拒绝。语法和 SELECT 限制由 `SelectSqlPolicy` 提供，`SqlExecutionService` 编排授权与 JDBC 执行，导出复用同一授权处理。

`SqlPermissionService` 编排 SQL 授权和改写，`SqlQueryScope` 维护查询作用域、来源列与输出别名，`SqlExpressionHelper` 检查表达式及嵌套查询。`preview_data` 展示最多 100 行预览，完整有界结果保存为 `result_id`，快照默认最多 10000 行；预览省略不等于快照截断。快照按 session 分目录且不自动到期，Python、图表、报告和导出只能读取当前用户、当前 session 的快照，并重新检查当前数据权限，拒绝将 `truncated=true` 的结果作为完整输入。内置聊天的 `export_table(result_id, title)` 最多从已有快照导出 10000 行 CSV，不重新查询，也不对 REST / CLI 暴露。

表列授权通过后，`SqlJoinValidationService` 继续校验原始 SQL 的 JOIN：只接受已启用、完整字段匹配且保持主表行粒度的多对一 / 一对一方向，并要求覆盖目标完整物理主键。此检查同样作用于超级管理员、外部工具和导出；关系查询返回 `ALLOWED` 也不能替代实际 SQL 校验。失败返回 `SQL_NOT_ALLOWED`，原因与 `Hint` 处理方式见 [多表查询操作与排障](semantic-layer.md#多表查询操作与排障)。

表列、关系、领域和 SQL 授权在操作开始时读取一致的数据范围快照，不跨请求缓存。物理缺失列不会进入查询投影。SQL 授权返回本次可见列快照，数据证据只在该范围内解析来源，导出证据记录实际执行的改写 SQL；执行后撤权或新增字段不会扩大本次证据范围。缺少执行快照时仅保留 SQL 记录并注明原因，不推断表列来源。

表达式及内部子查询都检查表列和函数权限，包括 `GROUP_CONCAT` 的排序、`ANY` / `ALL` / `SOME` 子查询、`TRIM`、`LIKE ... ESCAPE` 及分页表达式。未知语法默认拒绝。普通用户的主要 SQL 限制如下：

| 类别 | 当前规则 |
| --- | --- |
| 用户变量 | 不允许读取或赋值 MySQL 用户变量，如 `@v`、`@v := ...` |
| JSON 函数 | 不支持 `JSON_OBJECT`、`JSON_ARRAY`、`JSON_OBJECTAGG`、`JSON_ARRAYAGG`；允许白名单中的 `JSON_EXTRACT`、`JSON_UNQUOTE`、`JSON_LENGTH`、`JSON_CONTAINS` |
| 窗口与聚合 | 不支持窗口表达式、命名窗口及聚合 `FILTER` |
| 其他子句 | 不支持 `DISTINCT ON`、`TOP`、`FIRST`、`SKIP`、`START WITH / CONNECT BY`、`PREFERRING`；允许常规 `DISTINCT` |

标识符引用跟随目标数据源类型：MySQL、OceanBase、ClickHouse 使用反引号，PostgreSQL 等使用双引号。改写时物理表名取自授权记录，客户端提交的大小写只用于匹配和保留别名。逻辑外键的修改、禁用、单条和批量删除都检查两端表及连接列权限；删除和禁用不要求物理表仍然存在。

隐藏列引用检查采用保守规则：一个查询中任意授权表隐藏的同名列，不允许在该查询中显式引用，即使另一个表的同名列可见。遇到这类合法查询被拒绝时，应调整查询范围，不要跳过授权校验。元数据需要先完成同步；没有可见列元数据的表不能执行普通用户查询。

用户、角色和表列授权变更写入应用日志，包含操作者、目标及变更内容。部署时应保存相应日志。角色仍被用户引用时不能删除。

角色删除、创建带角色的用户、分配角色都在 Service 事务内锁定同一角色记录后再检查或写入，避免并发操作留下指向已删除角色的用户。取消分配角色（`roleId = 0`）无需角色锁。资料更新只写入显示名称，角色分配只写入角色 ID，避免将并发修改前的角色或其他用户字段写回。

## 接口

| 接口 | 用途 |
| --- | --- |
| `GET /api/sys/permissions` | 权限目录 |
| `GET /api/sys/role` | 角色列表；具备角色查看或角色分配权限即可访问，供分配角色时选择 |
| `GET /api/sys/role/{id}/capabilities` | 角色功能权限 |
| `PUT /api/sys/role/{id}/capabilities` | 全量替换功能权限，提交 `{ "codes": [] }` |
| `PUT /api/sys/role/{id}/data-scope` | 全量替换指定数据源的表白名单与隐藏列，Service 负责事务编排 |
| `GET /api/auth/me` | 当前角色、超级管理员标记、有效权限编码 |
| `POST /api/agent/session` | 服务端生成会话 ID 并登记本人归属，需要 `analysis:chat:use` |
| `PUT /api/sys/user/{id}/role` | 分配角色，提交 `{ "roleId": 0 }` 可取消分配 |
| `GET /api/datasource/options` | 聊天、表语义、逻辑外键或指标查看权限任一满足即可访问，按表授权过滤，不含连接凭据 |

功能权限和数据范围写接口要求超级管理员身份。用户资料更新接口只更新 `displayName`，角色分配使用独立的 `PUT /api/sys/user/{id}/role`。

聊天客户端应先创建会话，再将返回的 ID 用于 SSE；发送自定义会话 ID 不会自动认领会话。ID 的 `AGENTSCOPE_<userId>_` 前缀用于命名空间区分，授权仍以数据库归属记录为准。会话列表仅包含该 Agent 命名空间下已保存内容的会话，详见 [会话协议](architecture.md#会话与数据源协议)。

权限配置页面使用 `data-scope` 一次提交 `{ "datasourceId": 1, "tableNames": ["orders"], "hiddenColumns": { "orders": ["secret"] } }`。每张授权表都必须有隐藏列条目，无隐藏列时提交空数组；空表列表和空对象表示撤销该数据源的全部表列权限。Service 在同一事务内校验并保存，任一步骤失败则全部回滚。

配置页面只有完整加载当前角色、当前数据源的表列及已有授权后才允许保存。加载失败、切换角色或数据源、关闭对话框都会使已加载状态失效；加载失败不能被当作空授权保存。

权限撤销会阻止后续查询和工具调用，但不会删除历史会话、报告或证据。结果附件下载与聊天图表回放会重新检查归属及当前数据权限，还受快照有效期限制；历史内联图表的数据行不能绕过这些检查。已生成报告是独立成品，历史数据库 CSV 导出保留只读兼容，二者按原有能力权限及归属检查，不根据当前表列权限追溯撤销。删除结果附件只删除对应格式文件，不删除结果快照。

聊天图表的历史回放与重新生成都检查 SQL 和当前表列权限；会话读取授权不会替代源快照的数据授权。CSV 的 READY 状态检查同样适用于超级管理员。PAT 调用仍受所属用户的当前权限约束，工具发现成功不代表具备实际执行权限。详见 [图表](charts.md)、[CSV 导入](csv-import.md) 与 [外部接入](external-agent.md)。

## 验证

后端校验命令为 `mvn verify`；前端校验命令为 `npm test`、`npm run build` 和 `npm run lint:check`。MySQL 5.7 上的实际查询需要在部署环境验证，单元测试不会修改运行中的数据库。
