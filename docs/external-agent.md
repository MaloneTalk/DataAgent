# 外部 Agent 接入（REST + PAT + CLI + DSH）

Data Agent 支持外部 Agent 通过 PAT 调用只读问数工具和语义层维护操作，由调用方自行完成推理和编排。本文说明 PAT 鉴权、`/agent/**` REST 接口、`data-agent-cli`、DeepSeek Harness（DSH）插件和配套 Skill 的配置与使用。

## 1. 接入组成

| 能力 | 说明 |
| --- | --- |
| 个人访问令牌（PAT） | 用户自助创建、查看、吊销长期 Token；数据库只保存哈希和位掩码能力范围（1 问数、2 语义层维护） |
| `access:pat:manage` 权限 | 控制个人设置中的 PAT 管理页面和接口 |
| `/agent/**` REST 接口 | 校验 `User-Agent` 客户端版本并使用 PAT 鉴权，与 `/api/**` 的 JWT 会话完全隔离 |
| `/agent/public/**` 只读接口 | 无需 PAT，提供问数/维护指南、最低 CLI 版本与能力列表 |
| 问数工具 | 通过 `/agent/tools` 发现可用工具和参数，支持只读查询和指标选择确认 |
| 语义维护动态暴露 | 通过 `@CliOperation` 把 Controller 维护接口暴露到独立的 `/agent/maintenance/**` 通道 |
| `data-agent-cli` | npm CLI，负责登录、工具发现、工具调用、session 和 trace |
| `data-agent-cli skill-template` | 输出可保存到外部 Agent Skill 目录的 `SKILL.md` 内容 |
| `@malone-talk/data-agent-dsh` | DeepSeek Harness 官方插件，提供配置页、动态工具、Skill 和导出能力 |

通过 `data-agent-cli tools list` 查看当前可用工具，用 `data-agent-cli tools describe <name>` 查看参数。遇到指标歧义时，取得用户明确选择后调用 `confirm_metric_choice`，再按选定的 key 重读口径。已配置的指标使用 `query_metrics`，普通只读 SELECT 使用 `preview_data`。查询超时为 30 秒。两者都返回 `result_id` 和最多 100 行、16000 字符的预览。预览省略后续行时，快照仍可能完整。

检查结果的 `truncated`：为 `true` 时快照不完整，应缩小查询范围或调整聚合粒度后重新查询。快照绑定本次调用的用户与会话，不能跨会话复用。未截断快照可通过相同会话导出为 CSV：CLI 使用 `data-agent-cli export-result <result-id> --output result.csv`，或直接调用 `GET /agent/results/{resultId}/export`；导出不重新执行 SQL，导出后可在本地使用 Python 脚本分析。

## 2. 接入架构

外部 Agent 通过 CLI 或直接发送 HTTP 请求访问 `/agent/**`：

```text
外部 Agent -> CLI 或 HTTP -> /agent/tools/{name}
    -> CLI 版本校验 -> PAT 认证 -> 工具适配器 -> 业务服务 -> JDBC / 快照

外部 Agent -> CLI export-result -> /agent/results/{resultId}/export
    -> 客户端版本校验 -> PAT 认证 -> 快照权限重验 -> CSV 流

DSH 插件 -> /agent/tools、/agent/maintenance/operations、/agent/public/skill
    -> 动态注册工具、Skill 和维护操作 -> /agent/tools/{name} -> 业务服务
```

主要组件：

| 组件 | 作用 |
| --- | --- |
| `user_pat` / `/api/auth/pats` | PAT 创建、列表和吊销，仅保存哈希 |
| `AgentAuthInterceptor` | 校验 `/agent/**` 的 `User-Agent` 客户端/DSH 版本和 PAT，加载用户并检查启用状态 |
| `AgentToolController` | 提供 `/agent/health`、`/agent/tools`、`/agent/tools/{name}` |
| `AgentMaintenanceController` | 提供 `/agent/maintenance/operations` 动态发现和调用维护操作 |
| `AgentResultExportController` | 提供 `/agent/results/{resultId}/export`，按现有快照返回 CSV 流 |
| `AgentPublicController` | 提供无需 PAT 的 `/agent/public/skill` 和 `/agent/public/meta` |
| `DataAgentTool.cliToolMethods()` + `@CliTool` | 声明暴露为 REST 工具的方法；可同时标注 `@Tool`，或用 `@CliTool(name = ..., description = ...)` 独立声明仅外部可见工具 |
| `AgentToolInvoker` | 通过 Spring 代理调用工具，保留方法级权限切面，返回 `ToolResultBo` |
| `CliOperationRegistry` | 扫描 `@CliOperation` 方法，绑定 JSON 输入并通过 Spring 代理调用 Controller，保留 `@RequirePermission` 等切面 |

工具适配器将工作委托给业务服务。固定权限由 `@RequirePermission` 检查，表列授权和 SQL 校验由 Service 执行；异常统一转换为工具失败结果，`success=false` 不会记成操作成功。

## 3. 权限准备

在「系统管理 → 角色管理」中给需要自助创建 PAT 的角色授予：

```text
access:pat:manage 访问令牌：管理
```

超级管理员默认拥有该权限，但仍需要给普通角色显式授权。

`access:pat:manage` 只允许管理令牌。读取数据源和语义还需 `data:schema:read`，查询需 `analysis:sql:execute`，指标口径需 `semantic:metric:read`，并配置对应数据源下的表或视图及可见列。导出已有快照为 CSV 还需 `asset:export:create`。维护入口按操作要求对应的 `data:datasource:*`、`data:jdbc-driver:read/manage`、`semantic:*` 等权限。仅调用外部只读工具不要求 `analysis:chat:use`。PAT 能力位掩码只隔离问数入口和维护入口，具体操作仍按用户当前角色权限在执行时重新检查；`/agent/health` 和目录可访问不代表操作一定可执行。

## 4. 创建 PAT

登录 Web 后进入「API 访问令牌」页面（`/settings/tokens`）：

1. 点击「新建令牌」。
2. 填写名称，选择能力范围（问数、语义层维护，可同时选择，位掩码 1/2），选择有效期，默认 90 天。
3. 创建成功后立即复制 Token。Token 只显示一次。

每个用户最多保留 10 个未吊销且未过期的 PAT。

有效期允许在创建后的 1–365 天之间，省略时为 90 天。令牌到期、被吊销或用户停用后不能继续使用。

## 5. 安装和使用 CLI

CLI 需要 Node.js 20 或更高版本。

全局安装：

```bash
npm install -g @malone-talk/data-agent-cli
```

本地开发时也可以在仓库内构建并链接：

```bash
cd data-agent-cli
npm ci
npm run build
npm link
```

登录并保存配置：

```bash
data-agent-cli auth login
```

也可以直接传入 Token：

```bash
data-agent-cli auth login --token pat_xxx
```

默认 Base URL 是 `http://localhost:8080`。服务部署在其他地址时：

```bash
data-agent-cli auth login \
  --base-url https://dataagent.example.com \
  --token pat_xxx
```

检查登录状态：

```bash
data-agent-cli auth status
```

查看可用工具和参数定义：

```bash
data-agent-cli tools list
data-agent-cli tools describe get_tables
```

调用工具：

```bash
data-agent-cli tools call get_datasources --input '{}'

data-agent-cli tools call get_domains \
  --input '{"datasource_id":1}'

data-agent-cli tools call get_tables \
  --input '{"datasource_id":1,"domains":["sales"]}'

data-agent-cli tools call preview_data \
  --input '{"datasource_id":1,"sql":"SELECT ..."}'
```

Agent 场景建议使用 `--json`，或确保 stdout 不是 TTY。stdout 输出数据或错误 JSON，stderr 输出日志。

### 直接调用 REST

不使用 CLI 时，可直接发送 Bearer PAT；Base URL 使用服务根地址，不要追加 `/api`。客户端版本统一通过标准 `User-Agent` product token 传递：CLI 为 `data-agent-cli/<version>`，DSH 为 `data-agent-dsh/<pluginVersion> data-agent-cli/<cliVersion>`。版本号必须是 `major.minor.patch` 格式，预发布后缀按正式版本号比较，例如 `1.0.4-dev.xxx.1` 视为 `1.0.4`。所有 `/agent/**` 请求缺少或非法版本返回 `400 CLIENT_VERSION_INVALID`，低于最低版本返回 `426 CLIENT_VERSION_UNSUPPORTED`。最低版本由后端配置 `io.github.malonetalk.clients.min-cli-version`（环境变量 `CLI_MIN_VERSION`，默认 `1.0.4`）和 `io.github.malonetalk.clients.min-dsh-version`（环境变量 `DSH_MIN_VERSION`，默认 `0.9.0`）控制。CLI 会自动发送 `User-Agent`，直接调用 REST 时需要自行提供：

```bash
export DATAAGENT_TOKEN="pat_替换为实际令牌"

curl -H "Authorization: Bearer ${DATAAGENT_TOKEN}" \
  -H "User-Agent: data-agent-cli/1.0.4" \
  http://localhost:8080/agent/tools

curl -X POST http://localhost:8080/agent/tools/get_tables \
  -H "Authorization: Bearer ${DATAAGENT_TOKEN}" \
  -H "User-Agent: data-agent-cli/1.0.4" \
  -H "Content-Type: application/json" \
  -H "X-Session-Id: run-123" \
  -d '{"datasource_id":1,"domains":["sales"]}'
```

公开只读接口不需要 PAT；`/agent/public/skill` 仍会校验 `User-Agent` 客户端版本，`/agent/public/meta` 不做版本校验：

```bash
curl -H "User-Agent: data-agent-cli/1.0.4" http://localhost:8080/agent/public/skill
curl http://localhost:8080/agent/public/meta
```

`GET /agent/public/skill` 的 `data.content` 是后端内置的问数工具工作流与参数说明片段；`GET /agent/public/meta` 按 `User-Agent` 返回对应客户端的最低版本（`data.minVersion`：CLI 返回最低 CLI 版本，DSH 返回最低 DSH 插件版本），`data.features` 是当前服务端支持的 CLI 能力列表（例如 `resultExport`、`semanticMaintenance`）。`data-agent-cli skill` 需要本地已登录（或设置 `DATAAGENT_TOKEN`），否则提示 Agent 向用户询问 Base URL 和 PAT 并代为执行 `auth login --base-url <url> --token <pat>`；登录后会把 CLI 本地固定的认证、工具发现、session 与输出约定和该服务端片段拼接输出。服务端不可用时 CLI 仍会输出本地部分，并追加服务不可用提示及排查建议。

客户端展示适配通过标准 `User-Agent` 的 product token 识别，不新增查询参数：包含 `data-agent-dsh/<version>` 时按 DSH 处理，`/agent/public/skill` 返回不含 CLI 命令的原生工具指南，`/agent/tools` 与 `/agent/maintenance/operations`（含 `/{name}`）按 DSH 命名约定返回 `clientName`（例如 `dataagent_preview_data`、`dataagent_confirm_metric_choice`、`dataagent_maintenance_datasource_create`）并改写描述中的工具引用；不含 DSH token 时按 CLI 处理，`clientName` 与原始 `name` 相同。`name` 仍是服务端调用标识，调用 `/agent/tools/{name}` 和 `/agent/maintenance/operations/{name}` 时继续使用 `name`。以上响应的 `Vary` 头为 `User-Agent`。

DSH 请求的 `User-Agent` 同时携带 `data-agent-dsh/<pluginVersion>` 和 `data-agent-cli/<cliVersion>` 两个 product token，但服务端对 DSH 只校验 DSH 插件最低版本（默认 `0.9.0`），不校验其中的 CLI 版本（DSH 插件使用的 CLI 库版本由插件发布保证）；CLI 请求校验 `data-agent-cli` 最低版本（默认 `1.0.4`）。缺少或不可解析的对应版本返回 `400 CLIENT_VERSION_INVALID`，低于最低要求返回 `426 CLIENT_VERSION_UNSUPPORTED`。`/agent/**` 与 `/agent/public/skill` 都执行该版本校验。

导出已有快照时，直接 REST 调用为：

```bash
curl -H "Authorization: Bearer ${DATAAGENT_TOKEN}" \
  -H "User-Agent: data-agent-cli/1.0.4" \
  -H "X-Session-Id: run-123" \
  http://localhost:8080/agent/results/<resultId>/export \
  -o result.csv
```

该接口只读取已有 `result_id` 快照，不接收 SQL、不重新查询数据库；要求结果属于当前用户和 `X-Session-Id`、当前来源权限仍有效、具备 `asset:export:create` 权限且 `truncated=false`。CLI 在旧服务端上遇到导出接口 404 时会结合 `/agent/public/meta` 的 `features` 判断是否支持 `resultExport`，缺失能力时提示升级服务端。

接口返回统一 JSON 外层，工具调用的 `data` 包含 `text`、`metadata` 和 `traceId`。CLI/DSH 版本校验失败、PAT 鉴权失败、请求 JSON 无法解析等进入工具服务前的错误使用对应 HTTP 状态，响应包含数字 `code`、业务 `errorCode`、失败原因 `message` 和恢复建议 `hint`，并保留 `data` 字段。`/agent/health`、`/agent/tools` 的失败也使用这一 HTTP 错误结构。

`POST /agent/tools/{name}` 进入工具服务后，会话上下文建立、工具查找、工具参数转换、风险检查和实际执行失败均返回结构化工具结果。HTTP 状态及外层 `code` 仍为 `200`，外层 `errorCode` 为 `null`；内层 `data.metadata` 包含错误的数字 `code`、业务 `errorCode`、`message`、`hint` 及 `success: false`。`data.text` 是相同四个错误字段组成的 JSON 字符串，使 Agent 模型也能读取失败原因与处理建议。

例如，已通过 PAT 鉴权但缺少必填工具参数时，HTTP 200 响应为：

```json
{
  "code": 200,
  "errorCode": null,
  "message": "success",
  "data": {
    "text": "{\"code\":400,\"errorCode\":\"BAD_REQUEST\",\"message\":\"Missing parameter: sql\",\"hint\":\"Read the tool parameter schema and provide the required field: sql\"}",
    "metadata": {
      "code": 400,
      "errorCode": "BAD_REQUEST",
      "message": "Missing parameter: sql",
      "hint": "Read the tool parameter schema and provide the required field: sql",
      "success": false
    },
    "traceId": null
  }
}
```

客户端先处理 HTTP 错误，再检查工具结果的 `metadata.errorCode`，不能仅依据 HTTP 200 或外层 `code` 判断成功。CLI 保留这一判断并以退出码 `5` 表示工具失败。程序分支使用稳定业务码；`message` 用于展示失败原因，`hint` 用于决定如何修正调用，二者可能随具体场景变化。

服务端分别通过 `ErrorStatusCodes`、`ErrorCode`、`ErrorMessages`、`ErrorHints` 维护这四个字段，由 `ErrorType` 选择可复用的场景模板，再通过统一的 `BusinessErrorBuilder` 组装。例如，工具缺少参数仍使用 `BAD_REQUEST`，但原因和建议包含具体字段名。业务代码使用通用 `BusinessException`，HTTP 与工具输出消费同一份错误描述；维护工具时的用法见 [错误定义与组装](architecture.md#错误定义与组装)。

`tools describe` 从 `GET /agent/tools` 的目录中筛选工具和参数定义。

### 查询指标口径与关联路径

一次分析中请复用同一 `--session-id`，大小写须一致。浏览目录时省略 `metric_key` 和 `hint`。若 `metadata.hasMore` 为真，将 `metadata.nextCursor` 原样传给下一次请求的 `cursor`，省略 `page`。游标失效时从首页重新浏览。目录只提供摘要。

已知指标 key 时直接读取口径，也可以先按名称查找。以下命令分别演示名称检索、精确读取和表结构查询。

```bash
data-agent-cli tools call get_metric_caliber --session-id analysis-1 --json \
  --input '{"datasource_id":1,"hint":"上个月的客单价"}'

data-agent-cli tools call get_metric_caliber --session-id analysis-1 --json \
  --input '{"datasource_id":1,"metric_key":"average_order_value"}'

data-agent-cli tools call get_table_schema --session-id analysis-1 --json \
  --input '{"datasource_id":1,"table_name":"orders","target_tables":["customers","regions"]}'
```

`metric_key` 精确查询稳定 key，`hint` 按名称、别名或整句问题查找；同时传入时 key 优先。检查 `metadata.lookupStatus`：

- `RESOLVED`：可以使用口径。结果 `text` 包含业务属性、已配置的来源表、公式及展开的依赖定义；`metadata.metrics` 只是指标引用简表。
- `AMBIGUOUS` 且 `requiresClarification=true`：展示候选 key 与口径差异，等待用户明确选择，不能默认采用第一名。服务端在澄清完成前阻止当前会话执行数据操作。
- `AMBIGUOUS` 且 `requiresClarification=false`：问题包含多个独立指标，按各自名称分别查询，不要求用户二选一。
- `NOT_FOUND`：请用户补充名称或 key，不能自动套用建议项。

用户选择后，沿用首次查询的 session 通过 `confirm_metric_choice` 工具确认并重读：

```bash
data-agent-cli tools call confirm_metric_choice --session-id analysis-1 --json \
  --input '{"metric_key":"average_order_value"}'
data-agent-cli tools call get_metric_caliber --session-id analysis-1 --json \
  --input '{"datasource_id":1,"metric_key":"average_order_value"}'
```

`confirm_metric_choice` 是普通外部工具，可在 `tools list` 中看到，CLI 也保留便捷命令 `data-agent-cli tools confirm-metric average_order_value --session-id analysis-1`。返回的 `metadata.confirmed=false` 表示候选或其依赖定义已变化，需重新查询并请用户再次选择；`metadata.confirmed=true` 后仍须按所选 key 重读到 `RESOLVED`，才能继续执行 SQL。外部应用负责记录实际用户选择，不能把模型推测当成用户确认。

在同一会话、同一数据源下，逐个读取要输出的指标并取得 `RESOLVED` 后，调用 `query_metrics`。例如查询 2026 年 3 月的客单价，结束日不包含在区间内。

```bash
data-agent-cli tools call query_metrics --session-id analysis-1 --json \
  --input '{"datasource_id":1,"metric_keys":["average_order_value"],"time_range":{"start":"2026-03-01","end":"2026-04-01"}}'
```

CLI 会先解析 `--input` 中的 JSON。超出 JavaScript 安全整数范围的 ID 或高精度小数可能被舍入，重复字段只保留最后一个值。需要保留数字原文或检查重复字段时，请直接向 `POST /agent/tools/query_metrics` 发送原始 JSON，并沿用读取口径时的 `X-Session-Id`。

口径发生变化时重新读取。指标结果已应用倍率，百分比以比值返回，仅展示时乘以 100。若口径无法执行，向用户说明原因。跨表维度和筛选字段写成 `表名.字段名`，执行指标时必须能确定唯一可用的关联方案。

多表查询以指标来源表为 `table_name`，表和普通视图均可。省略 `target_tables` 或传空数组只返回结构；指定目标时，JOIN 候选 JSON 嵌在结果 `text` 的 `JOIN plans:` 后，包含中间表、完整字段配对、基数和阻断原因。最多传 5 个目标，每目标最多 3 跳，最终最多返回 3 个候选。仅采用 `joinPolicyStatus=ALLOWED` 的方案，继续读取中间表及其他参与表结构，结合业务口径选择路径。`truncated=true` 或 `NOT_FOUND_WITHIN_LIMITS` 不代表全局没有其他关联；实际 SQL 仍会重新授权和校验。详细规则见 [语义层文档](semantic-layer.md#4-agent-使用方式)。

`tools call` 支持 `--session-id`、`--json`、`--base-url`、`--token`、`--timeout` 和 `--verbose`；多数据源时须在 `--input` 的 JSON 中传 `datasource_id`。

可使用 `data-agent-cli check-update` 主动检查 npm 最新 CLI 版本以及当前服务端的 `minVersion`/`features`；服务端已不支持当前 CLI 时命令返回非零退出码并提示升级。CLI 自动更新检查可通过 `DATAAGENT_NO_UPDATE_CHECK=1` 关闭。

需要获取 `query_metrics` 或 `preview_data` 返回的完整有界快照时，使用相同 session 执行：

```bash
data-agent-cli export-result <result-id> --output result.csv
```

该命令调用 PAT 接口 `GET /agent/results/{resultId}/export`（同样需要 `User-Agent` 客户端版本和 `X-Session-Id`），只读取已有快照并按既有 CSV 规则流式返回 `text/csv`，不重新执行 SQL。它会重新校验当前用户、会话归属、来源表列权限、导出权限和未截断状态；`truncated=true` 的快照会被拒绝。CLI 将响应流写入本地文件并在失败或中断时清理临时文件，不打印 CSV 内容。需要进一步分析时，由外部 Agent 在本地终端运行 Python 脚本读取导出的 CSV，只输出必要汇总结果。

数据源「检查」、表关系图及指标「拆解」属于 Web 管理功能，操作见[语义层文档](semantic-layer.md)。指标图接口 `GET /api/metric/{id}/dependencies` 使用 Web JWT，返回图节点、边、直接使用方及定义版本；受限用户读取该图时，须配置可验证的来源表并具备全部依赖字段授权。PAT 不提供这些管理接口的访问权限。

### 语义层维护操作

语义层维护使用独立入口，不能通过 `tools call` 调用。使用具备语义层维护范围的 PAT：

```bash
data-agent-cli maintenance skill
data-agent-cli maintenance list
data-agent-cli maintenance describe datasource.create
data-agent-cli maintenance call datasource.create --input @datasource.json
```

服务端启动时扫描 Controller 上带 `@CliOperation` 的方法并注册为维护操作，发现结果包含操作名、说明、是否只读和 JSON Schema 参数说明。直接 REST 调用使用 `GET /agent/maintenance/operations`、`GET /agent/maintenance/operations/{name}` 和 `POST /agent/maintenance/operations/{name}`，请求体为展开后的 JSON 对象（路径/查询参数和请求体 DTO 字段位于同一层）。写操作需要用户确认；密码等敏感参数应使用文件或 stdin 输入，不进入日志和回复。数据源与 JDBC 驱动维护操作包括 `datasource.*` 和 `datasource.driver.list/get/install/confirmClass/delete`；驱动安装需要访问配置的 Maven 仓库，`driver.install` 会返回 `INSTALLING` 状态，需要继续调用 `datasource.driver.get` 轮询到 `READY`、`PENDING_CONFIRM` 或 `FAILED`，`driver.install` 和 `driver.confirmClass` 可能需要用户确认。

开发版 `data-agent-cli`（版本包含预发布后缀）支持 `--user-agent <value>` 临时覆盖请求头，可用于调试服务端的客户端适配，例如模拟 DSH：

```bash
data-agent-cli tools list --json \
  --user-agent "data-agent-dsh/0.9.0 data-agent-cli/1.0.4-dev"
data-agent-cli skill \
  --user-agent "data-agent-dsh/0.9.0 data-agent-cli/1.0.4-dev"
```

模拟 DSH 时，`skill` 只输出服务端返回的 DSH 原生指南，不再拼接 CLI 本地固定说明。

## 6. 使用 DeepSeek Harness（DSH）插件

DeepSeek Harness 用户可以直接安装官方 bundle 插件，无需手动安装 CLI 或 Skill：

```bash
dsh plugin --profile web add @malone-talk/data-agent-dsh
```

安装后在 DSH Web 的「插件」页面启用 `@malone-talk/data-agent-dsh`；打开插件详情，点击组件行 `@malone-talk/data-agent-dsh >`（row id `dataagent`）进入配置页，填写服务地址、PAT 和请求超时并保存。配置写入 profile 并触发热重载；未配置、baseUrl 无效或服务暂不可用时插件保持加载状态，配置补全后自动发现工具。也可以直接在 profile 的 `cordis.patch.yml` 中覆盖 `id: dataagent` 的 `config`，或使用环境变量 `DATAAGENT_TOKEN`。

插件行为：

- 请求携带 `User-Agent: data-agent-dsh/<插件版本> data-agent-cli/<CLI 版本>`；服务端对 DSH 只校验插件最低版本，不校验其中 CLI 版本，CLI 库版本由插件发布保证。
- 工具调用使用当前 DSH 会话派生的 `X-Session-Id`（`dsh-<agentId>`），同一会话的查询、指标确认、重读和导出保持一致。
- 启动和配置更新时从 `GET /agent/tools`、`GET /agent/maintenance/operations` 按服务端 `clientName` 动态注册问数工具和维护工具，例如 `dataagent_preview_data`、`dataagent_confirm_metric_choice`、`dataagent_maintenance_datasource_create`。语义维护写操作执行前通过 DSH `tools/pre-execute` 进入审批；PAT 缺少语义维护范围时跳过维护工具并记录告警。
- 注册静态工具 `dataagent_export_result`，按 `result_id` 将当前会话未截断快照导出为工作区 CSV。
- 注册 `data-agent-query` Skill，内容来自 `GET /agent/public/skill` 按 `User-Agent` 返回的 DSH 原生指南，并附加动态发现到的维护工具清单。
- 服务端新增工具或维护操作后需要重载/重启插件生效。

详细安装、配置和开发说明见 [data-agent-dsh/README.md](../data-agent-dsh/README.md)。

## 7. 安装 Skill

外部 Agent Skill 的 `SKILL.md` 由 `data-agent-cli` 内置输出，不再维护独立目录：

```bash
data-agent-cli skill-template
```

该命令不需要登录或访问网络，输出内容包含 `author: MaloneTalk`、`version`（取当前 CLI `package.json` 版本）等元信息、触发场景、缺少 CLI 时先征询用户是否允许 npm 全局安装，以及调用 `data-agent-cli skill` 获取完整认证、工具发现、问数流程、参数规则、session 和错误处理指南的说明。

不同 Agent 的 Skill 目录不同（Codex、Cursor、OpenCode 等），请按对应 Agent 约定将输出保存为 `data-query/SKILL.md`。如果已有旧版本同名 Skill，应按元信息识别并更新现有文件，不要新建重复 Skill。保存后 Agent 可以通过 `data-agent-cli skill` 获取当前服务端指南，通过 `data-agent-cli tools list` 和 `data-agent-cli tools describe` 获取当前工具定义。

## 8. Session 与 Trace

CLI 会自动发送 W3C `traceparent`。同一 session 在 30 分钟空闲窗口内复用同一个 traceId。

需要多次调用属于同一业务会话时传入：

```bash
data-agent-cli tools call get_tables \
  --session-id run-123 \
  --input '{"datasource_id":1,"domains":["sales"]}'
```

也可以设置 `DATAAGENT_SESSION_ID`。未提供时后端使用 `__default__` 默认会话。

CLI 将该值放入 `X-Session-Id`，后端生成 `CLIENT_<userId>_<外部ID>` 命名空间用于工具调用上下文。该标识用于外部调用分组，不创建 Web 聊天历史、不运行内置 ReAct 循环，也不与 `AGENTSCOPE_` 会话互通。调用方自行保存上下文和编排工具；多数据源时显式传 `datasource_id`。

指标查询、用户确认、重读及后续 SQL 须保持同一 session；不同分析使用不同 session。DSH 插件使用 `dsh-<agentId>` 作为上述外部 session 标识。

## 9. 配置

配置路径：

```text
Linux/macOS: ${XDG_CONFIG_HOME:-~/.config}/data-agent-cli/config.json
Windows:     %APPDATA%\data-agent-cli\config.json
```

示例：

```json
{
  "baseUrl": "http://localhost:8080",
  "token": "pat_xxx",
  "timeoutSeconds": 60
}
```

Token 优先级：`--token` > 配置文件 > `DATAAGENT_TOKEN`。

Base URL 的解析顺序为 `--base-url` > 配置文件 > `DATAAGENT_BASE_URL` > 默认地址；当前配置加载器会填入默认地址，因此部署到其他地址时建议通过 `auth login --base-url ...` 显式保存。交互式终端执行 `auth login` 时会显示当前 Base URL 和脱敏 PAT 前缀，可直接修改或回车保留；非交互式终端使用 `--token`、`DATAAGENT_TOKEN`，缺失时报错。默认请求超时 60 秒，可用 `--timeout` 覆盖。CLI 自动更新检查结果缓存到配置目录的 `update-check.json`，设置 `DATAAGENT_NO_UPDATE_CHECK=1` 可关闭自动检查；`data-agent-cli check-update` 可主动检查。

更多命令和退出码说明见 [data-agent-cli/README.md](../data-agent-cli/README.md)。

## 10. 安全与边界

- PAT 只能访问需要鉴权的 `/agent/**` 接口，不能访问 `/api/**` 用户接口；`/agent/public/**` 不校验 PAT，仅提供公开指南、最低版本与能力列表。
- 所有 `/agent/**` 和 `/agent/public/skill` 请求必须通过 `User-Agent` 提供合法的客户端版本；客户端低于后端最低版本时会被拒绝并提示升级。
- 工具内部仍会重新检查功能权限、数据源权限、表白名单和隐藏列。
- CLI 不保存明文 Token 到日志或错误信息。
- 配置文件以 0600 权限创建；Windows 的权限语义不同，应通过用户目录的访问控制保护本地配置。
- DSH 插件的 PAT 保存在插件配置（secret 字段）或 `DATAAGENT_TOKEN` 环境变量中，不在日志、工具描述或助手回复中输出。
- 外部接入范围为工具目录暴露的只读工具，以及基于已有 `result_id` 导出未截断快照 CSV。
- `preview_data` 只允许 SELECT，不替代数据库自身的只读账号约束。
