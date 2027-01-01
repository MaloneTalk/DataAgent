# 权限点与角色授权

一次操作需要同时通过功能权限、数据范围和资源归属检查。前端控制入口和按钮，后端执行最终授权。

## 配置角色

超级管理员进入「系统管理 → 角色管理」，先配置功能权限，再配置数据源下的表白名单、隐藏列和可见行，最后为用户分配角色。

- 用户关联一个角色。没有角色时只能使用登录、本人资料和修改本人密码等基础接口。
- 新建角色时可以选择复制已有角色，一次带出功能权限、表白名单、隐藏列和可见行；空白角色创建成功后可直接打开功能权限弹窗配置，弹窗支持常用权限预设和按模块全选。
- 权限码没有通配符或继承关系；查看权限不包含创建、修改、删除等权限。
- 没有授权表的数据源不能用于普通用户分析；新增表默认不可访问。隐藏列是黑名单，已授权表的新增列默认可见。
- 超级管理员由 `sys_user.is_super_admin` 标识，与角色 ID 无关。只有 `sys:role:grant` 限超级管理员；普通角色不能修改超级管理员账号。
- 后续请求和敏感工具调用会重读当前权限。撤权不会强制中止已经执行中的单次操作，也不会删除历史资产。

### 配置行级权限

为每张已勾选的表或视图选择「全部行」或「按条件」。按条件时，同一条「属于」中的多个值任选其一，多条条件必须同时满足。过滤字段可使用角色的隐藏列，用户仍无法在业务查询中引用这些列。全量访问的超级管理员不受角色行条件限制。

- 固定值支持文本和整数列。选择「等于」填写一个值，选择「属于」逐个输入值并按回车确认。空值不匹配。整数固定值须在有符号 64 位范围内（-9223372036854775808 至 9223372036854775807），无符号列也受此限制。
- 已清理的表、视图或隐藏列会在数据范围中单独列出，核对后点击「移除」再保存。行条件引用的字段已缺失或类型不匹配时，字段会标红，需重新选择字段、调整条件或撤销该表授权。已标记物理缺失的列仍可保留隐藏设置。
- 「当前用户 ID」只适用于与 DataAgent 本地账号 ID 含义一致的整数列，按登录用户或 PAT 所属用户执行等值过滤。业务系统的员工编号可能与账号 ID 不同，请先确认映射。
- 表、视图各自设置行权限，规则不会沿关联关系传播。只限制客户表不会限制订单表的销售总额。需要控制订单范围时，应直接限制订单表及可查询相同数据的视图。
- 普通 SQL 和指标均在各自的授权范围内关联、聚合和分页。条件缺失、字段失效或类型不支持时拒绝访问。每表最多 64 条条件，每个集合最多 1000 个值，每个固定值最长 512 个字符，每张表以及单次查询的行权限参数合计均不超过 4096 个。
- 如果输出表达式包含受行权限限制的子查询，请用 `AS` 指定列别名，避免数据库把带权限条件的表达式用作列标题。普通聚合列不受这项要求影响。

### 查看功能权限变更

在「系统管理 → 角色管理」选择目标角色的「变更日志」，可按时间倒序查看操作人、变更时间以及增加和移除的功能权限。查看需 `sys:role:read`。

保存功能权限时，只有权限集合实际发生变化才会记录变更前后的完整权限码。表白名单、隐藏列、行范围和用户角色分配不在这份记录中。

### 常用权限组合

| 用途 | 权限 |
| --- | --- |
| 智能问数 | `analysis:chat:use`、`data:schema:read`、`analysis:sql:execute`，以及目标表授权 |
| 按指标口径查询 | 在问数所需的数据权限、结构读取和 SQL 执行权限之外，还需 `semantic:metric:read`，并能访问口径依赖的表列 |
| 查看聊天历史 | `analysis:session:read`；查看他人会话另需 `analysis:session:read-all` |
| Python 分析 | `analysis:python:execute`，以及输入快照的数据权限；生成附件另需 `asset:export:create` |
| 生成图表 | 输入快照的 SQL、表列和会话权限；没有独立图表权限码 |
| CSV 导入 | `data:csv:import`、`semantic:table:sync`；页面还需 `data:datasource:read` |
| 管理本人 PAT | `access:pat:manage`；调用还受[令牌范围](external-agent.md#2-接口与令牌范围)、角色权限和表列授权约束 |
| 管理本人模型 | `analysis:chat:use`；只能管理本人私有模型，只能选择管理员启用的接入点 |
| 管理全局模型配置 / 接入点 | `sys:model:read`、`sys:model:update`、`sys:model:set-status`；拥有权限的用户也可创建本人私有模型 |
| 管理 JDBC 驱动 | 查看要求 `data:jdbc-driver:read`，Maven 安装、确认候选驱动类、删除要求 `data:jdbc-driver:manage`，上传驱动包单独要求 `data:jdbc-driver:upload`；`datasource-admin` 预设包含前两项，上传权限需显式授予 |
| 查看数据证据 | `asset:evidence:read`；普通用户只看本人会话，超级管理员可看全部 |
| 评价 SQL | 需具备 `asset:evidence:read`、`asset:evidence:feedback` 和 `analysis:sql:execute`，并通过来源权限校验。仅会话所有者能评价成功执行的 SQL。超级管理员也不能代评，无法核验来源的历史记录仅供审计查看 |
| 创建导出 | `asset:export:create`、`analysis:sql:execute`，以及输入快照的访问权限 |
| 查看导出列表 / 下载附件 | 分别要求 `asset:export:read` / `asset:export:download`；快照下载还会重验来源数据权限。仅超级管理员可下载无法核验来源的历史 CSV |
| 管理邀请码 | 查看要求 `sys:invite:read`；创建、启用和禁用要求 `sys:invite:manage`，创建和启用时另需 `sys:user:assign-role` |
| 批量创建用户 | 复用 `sys:user:create`；分配非空角色时另需 `sys:user:assign-role` |
| 批量启停用户 | 复用 `sys:user:set-status` |
| 管理第三方登录平台 | 查看要求 `sys:third-party-auth:read`；创建、修改、启停和删除要求 `sys:third-party-auth:manage`；`user-role-admin` 预设包含这两项 |

`analysis:session:read` 可独立打开聊天页查看历史；发送消息和新建会话需要 `analysis:chat:use`。聊天页顶部可选择可访问的数据源，未选择时使用默认范围，见[会话协议](architecture.md#会话与数据源协议)。

`semantic:table:sync` 可以读取并同步整个数据源的结构；Python 会在后端主机启动子进程。这两项能力应授予负责该数据源或分析环境的角色。JDBC 驱动安装会访问 Maven 仓库并写入后端驱动目录，`data:jdbc-driver:manage` 应仅授予管理员；`data:jdbc-driver:read` 可与数据源维护角色一起授予。

### 权限目录

实际目录由 `PermissionEnum` 定义，也可通过 `GET /api/sys/permissions` 获取。表中各编码均为独立权限。

| 分类 | 编码 |
| --- | --- |
| 分析 | `analysis:chat:use`、`analysis:sql:execute`、`analysis:python:execute` |
| 会话 | `analysis:session:read`、`analysis:session:delete`、`analysis:session:debug`、`analysis:session:read-all`、`analysis:session:delete-all` |
| 数据源 | `data:datasource:read`、`data:datasource:create`、`data:datasource:update`、`data:datasource:delete`、`data:datasource:set-status` |
| JDBC 驱动 | `data:jdbc-driver:read`、`data:jdbc-driver:manage`、`data:jdbc-driver:upload` |
| 结构与 CSV | `data:schema:read`、`data:csv:import`、`data:csv:delete` |
| 领域 | `semantic:domain:read`、`semantic:domain:create`、`semantic:domain:update`、`semantic:domain:delete` |
| 表语义 | `semantic:table:read`、`semantic:table:update`、`semantic:table:sync` |
| 列语义 | `semantic:column:read`、`semantic:column:update` |
| 逻辑关系 | `semantic:relation:read`、`semantic:relation:create`、`semantic:relation:update`、`semantic:relation:delete` |
| 指标 | `semantic:metric:read`、`semantic:metric:create`、`semantic:metric:update`、`semantic:metric:delete` |
| 报告 | `asset:report:generate`、`asset:report:read`、`asset:report:delete` |
| 导出 | `asset:export:create`、`asset:export:read`、`asset:export:download`、`asset:export:delete` |
| 数据证据 | `asset:evidence:read`、`asset:evidence:feedback` |
| 用户 | `sys:user:read`、`sys:user:create`、`sys:user:update`、`sys:user:set-status`、`sys:user:reset-password`、`sys:user:assign-role` |
| 邀请码 | `sys:invite:read`、`sys:invite:manage` |
| 角色 | `sys:role:read`、`sys:role:create`、`sys:role:update`、`sys:role:delete`、`sys:role:grant` |
| MCP 配置 | `sys:mcp:read`、`sys:mcp:update`、`sys:mcp:set-status` |
| 模型配置 | `sys:model:read`、`sys:model:update`、`sys:model:set-status` |
| 第三方登录 | `sys:third-party-auth:read`、`sys:third-party-auth:manage` |
| PAT | `access:pat:manage` |

## 后端执行规则

### 权限检查与 SQL 授权

| 检查 | 实现位置 |
| --- | --- |
| JWT/PAT 解析、身份建立与清理 | HTTP 认证拦截器 |
| 固定功能权限码 | `@RequirePermission` 与方法级 AOP |
| 表、列、行权限及 SQL 授权改写、JOIN 规则 | 对应 Service |
| 会话、快照和资产归属 | 专门的授权服务 |
| 按业务分支决定的权限 | 对应 Service，例如 Python 生成附件时检查导出权限 |

业务 HTTP 接口必须声明 `@RequirePermission`；本人基础接口使用 `@LoginRequired`，登录、注册和初始化接口单独放行。`@LoginRequired` 的 `allowWhenPasswordChangeRequired` 默认 `false`，方法级声明优先于类级；账号被管理员创建或重置密码后，仅允许访问显式豁免的接口。未声明策略的 `/api/**` 入口默认拒绝，包括超级管理员。

非 Controller 方法从可信参数显式取得用户身份，例如：

```java
@RequirePermission(value = ANALYSIS_SQL_EXECUTE, userId = "#context.userId()")
```

权限声明放在公共实现方法上，Service 接口只定义业务契约。切面重读用户和当前权限，在事务前执行。多个权限默认全部满足，`anyOf = true` 表示任一满足。Service 不读取 HTTP ThreadLocal。CSV Worker 调用独立的 Service Bean，工具调用保留 Spring 代理，确保授权切面生效。

SQL 执行由 `SqlExecutionService` 编排：

1. 检查 SELECT 语法、当前数据源和功能权限。
2. 按表白名单和隐藏列校验 SQL，在每处物理来源内应用行条件并只投影可见列。WHERE、ORDER BY、GROUP BY、HAVING 等表达式也检查字段权限。
3. 校验原始 JOIN 的启用关系、完整字段配对、基数方向和目标完整物理主键。
4. 调用纯 JDBC 执行器；保存本次授权列范围和生效的行范围摘要，供证据和后续结果重验使用。

未知语法默认拒绝。普通用户不能使用跨库引用、CTE、用户变量、窗口表达式、不支持的 FROM 结构或未列入安全名单的函数。隐藏列采用保守的同名列限制，不能通过别名、子查询或 UNION 绕过。JOIN 校验也作用于超级管理员，详见[多表查询规则](semantic-layer.md#多表查询操作与排障)。

### 会话、快照与资产

- 会话归属以数据库记录为准，不通过解析 sessionId 授权。`read-all` 只扩大会话读取范围，不授予删除他人会话或读取他人数据证据的权限。
- 会话创建时绑定模型配置，模型配置的共享/私有归属与启用状态在创建会话和每轮对话前重新校验；会话内不提供切换模型。
- 普通用户的报告、导出和证据限本人会话，超级管理员可访问全量范围。
- 普通用户查看历史证据时，系统按当前权限重新核验结果来源、表列、行范围、关联规则，以及所引用指标的读取权限和口径版本。跨轮导出和 Python 分析也会复核输入快照的指标版本。若任一来源无法核验（包括旧记录缺少引用、权限已回收或口径版本已变），该回答只显示状态和提示。原始审计记录仍保留，具有证据查看权限的超级管理员可以查看完整历史。行过滤生效时，证据和报告展示原始查询及「已应用行级权限」提示。
- SQL/Python 快照按 session 保存。后续分析、绘图、下载必须匹配 session 和结果引用，并重新检查当前数据源、表列、行范围及 JOIN 权限；外部 CLI 导出快照 CSV 同样需要 `asset:export:create` 并重验这些归属与权限。
- 生效行范围变化后，旧快照及其 Python 派生结果需重新查询，图表、导出、下载及报告引用也受限。旧版快照仅在来源均不限行时可继续使用。该检查不会追踪业务库中单条数据的归属变化，也不会撤回已生成的报告、历史回答或已下载文件。
- 快照没有有效期或定时清理。`truncated=true` 的结果不能用于完整分析或导出；导出行数上限跟随 `analysis-results.max-rows`。
- 历史图表展示会重验源快照权限；已生成报告是独立成品，按报告能力和会话归属访问。
- PAT 使用所属用户的当前权限；工具发现成功不代表可以执行所有工具。

### 数据源连接检查

新增数据源和 `POST /api/datasource/test` 要求 `data:datasource:create`。已保存数据源的连接测试及实时物理对象查看要求 `data:datasource:update`。

实时对象查看使用数据库连接账号可见的元数据，不按分析用户的表白名单过滤，应交给数据源维护人员。它不授予数据查询或同步能力。操作说明见[数据源配置](configuration.md#测试连接与查看物理对象)。

### 普通视图

普通视图与表共用语义管理和授权入口，但必须单独授权视图及其输出列。底表的表权限、隐藏列和行范围不会自动传递到视图，视图授权也不会授予底表访问权。CSV 数据源仅允许使用已就绪的导入表。

视图列来自 JDBC 元数据，不推断底表主键和索引。连接账号仍需具有数据库要求的视图查询及元数据读取权限。

### 业务唯一键

业务唯一键使用表语义权限，不增加独立权限码：

- 读取要求 `semantic:table:read` 和目标表授权；修改、清空或重置要求 `semantic:table:update`。
- 修改同时检查原键和新键的全部字段。前端编辑候选字段还需 `semantic:column:read`。
- 组合键中任一字段不可见时，不能只展示或修改剩余部分。管理响应隐藏整组键；Agent 返回空键集合，避免把部分列误当成唯一键。

配置方法见[业务唯一键](semantic-layer.md#业务唯一键)。

### 指标定义与依赖

指标拆解要求 `semantic:metric:read`，并检查整个依赖闭包涉及的表和字段。任一引用未授权时拒绝拆解，直接使用方列表仅返回可读指标。受限用户查看 SQL 指标拆解前必须绑定来源表；前端来源表选择还需 `semantic:table:read`。

`get_metric_caliber` 和 `query_metrics` 均要求 `semantic:metric:read` 并重读当前定义与权限。同表维度提示还要求 `data:schema:read`。执行还要求 `analysis:sql:execute`，每个根指标必须在同一用户、会话和数据源下取得 `RESOLVED`，执行时版本须与已读口径一致。同名指标出现歧义时，必须由用户确认；澄清完成前会阻止 SQL、Python、图表、报告和导出。具体规则见[指标依赖](semantic-layer.md#7-指标依赖拆解)。

## 接口

| 接口 | 用途 |
| --- | --- |
| `GET /api/sys/permissions` | 权限目录 |
| `GET /api/sys/permission-presets` | 常用功能权限预设组合 |
| `POST /api/sys/role/{id}/copy` | 复制已有角色的功能权限与数据范围，创建新角色 |
| `GET /api/sys/role/{id}/active-invite-count` | 删除角色前统计启用中的邀请码数量 |
| `DELETE /api/sys/role/{id}?disableInviteCodes=false` | 删除角色；存在启用邀请码时默认冲突，确认后传 `true` 一并禁用 |
| `GET /api/auth/setup-status` | 公开查询系统是否需要首次初始化 |
| `POST /api/auth/setup` | 空用户库创建第一个超级管理员；已有用户返回 `SYSTEM_ALREADY_INITIALIZED` |
| `GET /api/auth/me` | 当前用户、角色、强制改密标记及有效权限 |
| `POST /api/auth/change-password` | 校验旧密码后修改本人密码，递增 `token_version` 使旧 token 失效 |
| `POST /api/auth/register` | 公开邀请码注册；消耗邀请码并创建指定角色账号，不签发 token |
| `GET/POST/PUT/DELETE /api/sys/third-party-auth`、`PUT /api/sys/third-party-auth/{id}/enable`、`PUT /api/sys/third-party-auth/{id}/disable` | 第三方登录平台配置；读取要求 `sys:third-party-auth:read`，管理要求 `sys:third-party-auth:manage` |
| `GET /api/sys/role/{id}/capabilities` | 角色功能权限 |
| `PUT /api/sys/role/{id}/capabilities` | 全量替换功能权限，提交 `{ "codes": [] }` 会清空该角色的功能权限 |
| `GET /api/sys/role/{id}/capability-logs` | 分页查看功能权限变更，传 `page` 和 `pageSize` |
| `GET /api/sys/role/{id}/data-scope?datasourceId=1` | 读取指定数据源下的完整授权、过滤字段类型和版本，要求 `sys:role:grant` |
| `PUT /api/sys/role/{id}/data-scope` | 按版本原子替换指定数据源的表白名单、隐藏列和行范围，要求 `sys:role:grant` |
| `PUT /api/sys/user/{id}/role` | 分配角色；`{ "roleId": 0 }` 取消分配 |
| `POST /api/sys/user/batch` | 批量创建账号，返回一次性初始密码 |
| `PUT /api/sys/user/batch-status` | 批量启停账号，忽略已达到目标状态的用户 |
| `GET /api/sys/invite-code` | 邀请码分页列表，支持角色和启停状态筛选 |
| `POST /api/sys/invite-code` | 为角色创建邀请码，提交 `expiryDays`（0 永不过期）和 `maxUses`（0 不限次数） |
| `PUT /api/sys/invite-code/{id}/status` | 启用或禁用邀请码 |
| `GET /api/datasource/options` | 按当前授权返回数据源摘要，不含凭据 |

读取数据范围时，`columnTypes` 按表名、列名返回字段的过滤类型。`INTEGER` 支持固定值和当前用户 ID，`TEXT` 仅支持固定值，`UNAVAILABLE` 表示字段物理缺失或类型不支持。保存时省略 `columnTypes`，将读取到的 `scopeVersion` 原样传回。下面的授权允许查看华东和华北由本人负责的订单。

```json
{
  "datasourceId": 1,
  "tableNames": ["orders"],
  "hiddenColumns": { "orders": ["owner_user_id"] },
  "rowPolicies": {
    "orders": {
      "mode": "FILTERED",
      "conditions": [
        { "column": "region_code", "operator": "IN", "source": "FIXED", "values": ["EAST", "NORTH"] },
        { "column": "owner_user_id", "operator": "EQ", "source": "CURRENT_USER_ID" }
      ]
    }
  },
  "scopeVersion": "<读取到的授权版本>"
}
```

每张授权表都必须有隐藏列和行范围条目。无隐藏列时提交空数组，全部行写作 `{"mode":"ALL","conditions":[]}`。`FIXED` 传字符串数组，`EQ` 只接受一个值，`CURRENT_USER_ID` 不传固定值。撤销全部授权时提交空表列表和两个空对象。如果读取到 `INVALID`，对应表的行权限缺失或损坏，须重新选择行范围或撤销表授权。版本冲突时重新打开数据范围配置。

- 隐藏列或行权限的表名集合与授权表名单不一致时，返回 `ROLE_DATA_SCOPE_INCOMPLETE`。
- 整数固定值格式错误或超出有符号 64 位范围时，返回 `ROW_POLICY_INTEGER_INVALID`。
- 单独保存表名单只能保留或撤销已有授权。新增表会返回 `ROLE_TABLE_GRANT_REQUIRES_DATA_SCOPE`，请通过 `PUT /api/sys/role/{id}/data-scope` 同时提交表、列和行权限。单独修改隐藏列不改变行权限。

授权写入由 Service 事务协调。角色删除和角色分配锁定同一角色记录，避免留下指向已删除角色的用户；被用户引用的角色不能删除。角色仍存在启用中的邀请码时删除默认返回冲突，管理员确认后传 `disableInviteCodes=true`，服务在同一事务内禁用邀请码、清理授权并删除角色。邀请码注册在事务中用 `used_count` CAS 占用次数；邀请码无效、并发注册冲突和用户名重复分别返回 `INVITE_CODE_INVALID`、`INVITE_CODE_USAGE_CONFLICT`、`USERNAME_ALREADY_EXISTS` 等独立业务错误码。

角色授权、用户角色分配、PAT 操作及第三方账号解绑用 `@OperationLog` 记录操作者、目标和完成摘要，不记录完整请求或令牌。应用日志输出见[日志说明](observability.md)。[角色功能权限变更](#查看功能权限变更)单独保存在元数据库的 `role_capability_log` 表中。

## 二次验证（2FA）

敏感操作受角色和用户策略保护。`@RequirePermission(secondFactorSensitive = true)` 声明需要按策略校验的操作；执行前按以下规则判断：

- 角色 `force_second_factor` 为开启（新建和迁移角色默认开启）或超级管理员时，必须已绑定 TOTP/Passkey 并通过 step-up 验证；个人无法关闭。
- 角色不强制时，用户可在「个人中心 → 个人强制二次验证」控制；个人开关与角色均不强制时忽略 2FA，即使已绑定因子。
- 策略要求但尚未绑定因子时返回 `SECOND_FACTOR_SETUP_REQUIRED`，界面只提示并引导到个人中心绑定，不强制跳转。
- 已绑定因子后，管理二次验证方式必须通过 TOTP、Passkey 或恢复码完成 step-up；未绑定时才允许使用当前密码完成首次绑定。
- 2FA 属于用户私密信息，管理员不能查看、修改或重置用户的二次验证方式；恢复码用于用户丢失设备后的自助恢复。敏感操作 step-up token 默认有效期 30 分钟，通过 `X-Step-Up-Token` 传递。
- CLI/外部 Agent 可通过 PAT 调用 `/agent/2fa/**` 完成 TOTP/恢复码验证或创建浏览器验证会话；内置 Agent 在敏感工具前挂起并通过浏览器完成验证后恢复原工具调用。
