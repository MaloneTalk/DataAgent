# 外部 Agent 接入（REST + PAT + CLI + DSH）

Data Agent 支持外部 Agent 通过 PAT 调用只读问数工具和语义层维护操作，由调用方自行完成推理和编排。本文说明 PAT 鉴权、`/agent/**` REST 接口、`data-agent-cli`、DeepSeek Harness（DSH）插件和配套 Skill 的配置与使用。

## 1. 接入组成

| 能力 | 说明 |
| --- | --- |
| 个人访问令牌（PAT） | 选择问数、语义层维护或两者，令牌明文仅在创建时显示一次 |
| `access:pat:manage` 权限 | 控制「API 访问令牌」页面和令牌管理接口 |
| 受保护的 REST 接口 | 校验 `User-Agent` 客户端版本并使用 PAT 鉴权，与 `/api/**` 的 JWT 会话完全隔离 |
| `/agent/public/**` 只读接口 | 无需 PAT，提供问数/维护指南、最低 CLI 版本与能力列表 |
| 问数工具 | 通过 `/agent/tools` 发现可用工具和参数，支持只读查询和指标选择确认 |
| 语义维护动态暴露 | 通过 `/agent/maintenance/operations` 查看可用操作、参数和读写属性 |
| `data-agent-cli` | npm CLI，负责登录、工具发现、工具调用、session 和 trace |
| `data-agent-cli skill-template` | 输出可保存到外部 Agent Skill 目录的 `SKILL.md` 内容 |
| `@malone-talk/data-agent-dsh` | DeepSeek Harness 官方插件，提供配置页、动态工具、Skill 和导出能力 |

通过 `data-agent-cli tools list` 查看当前可用工具，用 `data-agent-cli tools describe <name>` 查看参数。遇到指标歧义时，取得用户明确选择后，将当前组的 `choiceId` 和所选 key 传给 `confirm_metric_choice`，再按选定的 key 和原始 `hint` 重读到 `RESOLVED`。已配置的指标使用 `query_metrics`，普通只读 SELECT 使用 `preview_data`。查询超时为 30 秒。两者都返回 `result_id` 和最多 100 行、16000 字符的预览。预览省略后续行时，快照仍可能完整。

检查结果的 `truncated`：为 `true` 时快照不完整，应缩小查询范围或调整聚合粒度后重新查询。快照绑定本次调用的用户与会话，不能跨会话复用。未截断快照可通过相同会话导出为 CSV：CLI 使用 `data-agent-cli export-result <result-id> --output result.csv`，或直接调用 `GET /agent/results/{resultId}/export`；导出不重新执行 SQL，导出后可在本地使用 Python 脚本分析。

## 2. 接口与令牌范围

CLI、DSH 和直接 REST 调用使用同一套接口。先用 `GET /agent/public/meta` 查看最低版本和服务能力，再用 `GET /agent/health` 核对令牌。按任务选择对应的目录。

| 接口 | 所需 PAT 范围 | 校验客户端版本 |
| --- | --- | --- |
| `GET /agent/public/meta` | 无需 PAT | 否 |
| `GET /agent/public/skill` | 无需 PAT | 是 |
| `GET /agent/health` | 任一有效 PAT | 是 |
| `GET /agent/tools`、`POST /agent/tools/{name}` | 问数 | 是 |
| `GET /agent/results/{resultId}/export` | 问数 | 是 |
| `GET /agent/maintenance/operations`、`GET` 或 `POST /agent/maintenance/operations/{name}` | 语义层维护 | 是 |

## 3. 权限准备

超级管理员在「系统管理 → 角色管理」中给需要自助管理令牌的角色授予 `access:pat:manage`。这项权限只控制令牌管理。外部问数无需 `analysis:chat:use`，执行时仍会检查用户当前的角色权限和表列范围。

| 任务 | 角色权限 |
| --- | --- |
| 读取领域、表或字段结构 | `data:schema:read` |
| 执行只读 SQL | `analysis:sql:execute` |
| 读取指标口径并执行查询 | `semantic:metric:read` 和 `analysis:sql:execute`，还需能访问依赖表列 |
| 导出已有快照 | `asset:export:create`，并通过来源权限复核 |
| 维护数据源、JDBC 驱动或语义 | 按具体操作授予相应的[功能权限](permissions.md#权限目录) |

若 `GET /agent/health` 成功，但目录请求返回 `403 FORBIDDEN`，先检查 PAT 是否勾选相应范围。若能读取目录但执行被拒绝，再检查角色权限和数据范围。

## 4. 创建 PAT

登录 Web 后进入「API 访问令牌」页面（`/settings/tokens`）：

1. 点击「新建令牌」。
2. 填写名称，选择能力范围（问数、语义层维护，可同时选择，默认仅问数），选择有效期，默认 90 天。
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

默认 Base URL 是后端地址 `http://localhost:8080`。仓库 Compose 的前端端口 `3000` 不转发 `/agent/` 请求。服务部署在其他地址时，请填写能访问 `/agent/` 的服务根地址。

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

Base URL 使用服务根地址，无需追加 `/api`。需要认证的接口使用 `Authorization: Bearer <PAT>`。CLI 与 DSH 自动发送 `User-Agent`，直接调用 REST 时请按[接口要求](#2-接口与令牌范围)提供客户端版本。以下示例使用 CLI 格式，请按服务返回的 `data.minVersion` 核对版本。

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

`GET /agent/public/skill` 的 `data.content` 提供工具使用指南。`GET /agent/public/meta` 按 `User-Agent` 返回对应客户端的最低版本 `data.minVersion` 和服务能力列表 `data.features`。版本比较使用 `major.minor.patch`，忽略预发布后缀。版本缺失或无法解析时返回 `400 CLIENT_VERSION_INVALID`，版本过低时返回 `426 CLIENT_VERSION_UNSUPPORTED`。

客户端展示适配通过标准 `User-Agent` 的 product token 识别，不新增查询参数：包含 `data-agent-dsh/<version>` 时按 DSH 处理，`/agent/public/skill` 返回不含 CLI 命令的原生工具指南，`/agent/tools` 与 `/agent/maintenance/operations`（含 `/{name}`）按 DSH 命名约定返回 `clientName`（例如 `dataagent_preview_data`、`dataagent_confirm_metric_choice`、`dataagent_maintenance_datasource_create`）并改写描述中的工具引用；不含 DSH token 时按 CLI 处理，`clientName` 与原始 `name` 相同。`name` 仍是服务端调用标识，调用 `/agent/tools/{name}` 和 `/agent/maintenance/operations/{name}` 时继续使用 `name`。以上响应的 `Vary` 头为 `User-Agent`。

DSH 发送 `data-agent-dsh/<pluginVersion> data-agent-cli/<cliVersion>`，服务只校验插件版本。CLI 发送 `data-agent-cli/<version>`，服务校验 CLI 版本。

导出时将 `RESULT_ID` 换成查询返回的 `result_id`，并沿用查询时的 `X-Session-Id`。

```bash
RESULT_ID="替换为查询返回的结果标识"
curl -fS -H "Authorization: Bearer $DATAAGENT_TOKEN" \
  -H "User-Agent: data-agent-cli/1.0.4" \
  -H "X-Session-Id: run-123" \
  "http://localhost:8080/agent/results/$RESULT_ID/export" \
  -o result.csv
```

该接口只读取已有 `result_id` 快照，不接收 SQL、不重新查询数据库；要求结果属于当前用户和 `X-Session-Id`、当前来源权限仍有效、具备 `asset:export:create` 权限且 `truncated=false`。CLI 在旧服务端上遇到导出接口 404 时会结合 `/agent/public/meta` 的 `features` 判断是否支持 `resultExport`，缺失能力时提示升级服务端。

### 判断工具调用是否成功

除 CSV 下载外，接口返回统一 JSON 外层，工具调用的 `data` 包含 `text`、`metadata` 和 `traceId`。CLI/DSH 版本校验失败、PAT 鉴权失败、请求 JSON 无法解析等进入工具服务前的错误使用对应 HTTP 状态，响应包含数字 `code`、业务 `errorCode`、失败原因 `message` 和恢复建议 `hint`，并保留 `data` 字段。`/agent/health`、`/agent/tools` 的失败也使用这一 HTTP 错误结构。

`POST /agent/tools/{name}` 进入工具执行阶段后，工具查找、工具参数转换、风险检查和实际执行失败均返回结构化工具结果。HTTP 状态及外层 `code` 仍为 `200`，外层 `errorCode` 为 `null`；内层 `data.metadata` 包含错误的数字 `code`、业务 `errorCode`、`message`、`hint` 及 `success: false`。`data.text` 是相同四个错误字段组成的 JSON 字符串，使 Agent 模型也能读取失败原因与处理建议。

例如，使用具备问数范围的 PAT 调用 `preview_data` 时漏传 `sql`，HTTP 200 响应为：

```json
{
  "code": 200,
  "errorCode": null,
  "message": "success",
  "data": {
    "text": "{\"code\":400,\"errorCode\":\"TOOL_PARAMETER_MISSING\",\"message\":\"Missing parameter: sql\",\"hint\":\"请查看工具参数 schema，并提供必填字段：sql\"}",
    "metadata": {
      "code": 400,
      "errorCode": "TOOL_PARAMETER_MISSING",
      "message": "Missing parameter: sql",
      "hint": "请查看工具参数 schema，并提供必填字段：sql",
      "success": false
    },
    "traceId": null
  }
}
```

客户端先处理 HTTP 错误，再检查工具结果的 `metadata.errorCode`，不能仅依据 HTTP 200 或外层 `code` 判断成功。CLI 保留这一判断并以退出码 `5` 表示工具失败。程序分支使用稳定业务码；`message` 用于展示失败原因，`hint` 用于决定如何修正调用，二者可能随具体场景变化。

参数缺失（`TOOL_PARAMETER_MISSING`）或类型不符（`TOOL_PARAMETER_INVALID`）时，用 `data-agent-cli tools describe <name>` 核对当前工具的必填字段和类型。工具不存在（`TOOL_NOT_FOUND`）时，重新读取 `GET /agent/tools` 目录。

### 查询指标口径与关联路径

一次分析中请复用同一 `--session-id`，大小写须一致。浏览目录时省略 `metric_key` 和 `hint`。若 `metadata.hasMore` 为真，将 `metadata.nextCursor` 原样传给下一次请求的 `cursor`，省略 `page`。游标失效时从首页重新浏览。目录只提供摘要。

已知指标 key 时精确检索，也可以先按名称查找。以下命令分别演示名称检索、精确读取和表结构查询。

```bash
data-agent-cli tools call get_metric_caliber --session-id analysis-1 --json \
  --input '{"datasource_id":1,"hint":"上个月的客单价"}'

data-agent-cli tools call get_metric_caliber --session-id analysis-1 --json \
  --input '{"datasource_id":1,"metric_key":"average_order_value"}'

data-agent-cli tools call get_table_schema --session-id analysis-1 --json \
  --input '{"datasource_id":1,"table_name":"orders","target_tables":["customers","regions"]}'
```

先识别用户最终要查的指标，保留口径限定并排除仅用于分组或筛选的字段。`metric_key` 精确查询稳定 key，`hint` 按名称或别名检索，同时传入时 key 优先。工具按词匹配，不判断否定或纠正。仅当原句提到的指标都要查时才传原句。例如“不看退款额，只看净销售额”传 `hint="净销售额"`。重读或重查时，从调用历史取回触发本轮澄清时实际传入的 `hint`。按 `metadata.lookupStatus` 处理返回结果。

- `RESOLVED` 的 `metadata.items` 可能只覆盖部分目标。逐项核对 `name`、命中词 `matchedTerm` 和命中来源 `matchedBy`（如有）、说明、结果类型 `valueType`、单位 `unit` 和币种 `currencyCode`（如有）。只补查遗漏或不符的目标。补查时若 `matchedTerm` 只覆盖部分名称，核实未命中的业务限定，仍不确定先问用户。每项包含 `metricKey`、`name` 和 `sourceTable`，可选字段 `description` 提供最多 80 个字符的说明，`calculationType` 标明计算类型。有共同可见时间列时提供 `timeField`。有 `data:schema:read` 权限时，按 `sourceTable` 查找 `metadata.dimensionsByTable`，使用对应的 `field` 进行同表分组。更多维度和跨表关系用 `get_table_schema` 查询。
- `AMBIGUOUS` 且 `requiresClarification=true`：展示候选 key、简短说明、已配置的结果类型、单位和币种、来源表和可见的时间列，等待用户明确选择，不能默认采用第一名。澄清完成前，服务端会阻止当前会话执行数据操作。每次只返回当前组候选，如有 `metadata.matchedTerm`，向用户标明正在确认的词。重读后若仍为 `AMBIGUOUS`，请用户选择当前组并再次确认、重读。全部确认后，`RESOLVED` 一并返回所选指标和独立命中的指标。
- `REREAD_REQUIRED` 表示当前组已确认，但重读的 key 或原始 `hint` 缺失或不匹配。将 `metadata.confirmedMetricKey` 作为 `metric_key`，在同一会话和数据源带原始 `hint` 重读，无需再次确认。
- `CANCEL_REQUIRED` 表示交叉短语无法唯一确定指标组合、候选无法恢复或原问题重查超限。
- `NOT_FOUND`：若 `metadata.restartRequired=true`，表示本轮选择已失效。在原会话和数据源用原始 `hint` 重新检索，省略 `metric_key`。其他情况请用户补充名称或 key，不能自动套用建议项。

名称末尾有括注时，可按括注前的名称检索，核对时仍要看完整名称。短语检索得到 `RESOLVED` 后，`metadata.suggestions` 可列出最多 3 个名称更完整的其他指标，多指标问题也可返回建议。`NOT_FOUND` 可提供最多 5 条建议。例如“查询付费转化”可补全为“付费转化率”。两种建议均提供已配置的 `valueType`、`unit` 和 `currencyCode`，须经用户确认后按 `metric_key` 重新检索，不能直接执行。

用户可以在任一组取消整轮澄清。当前组没有合适的指标、收到 `CANCEL_REQUIRED` 或找不回原始 `hint` 时，请用户决定是否取消。用户明确同意后，在同一会话调用 `confirm_metric_choice`，传 `{"choice_id":"<当前响应中的 choiceId>","cancel":true}`，省略 `metric_key`。收到 `metadata.cancelled=true` 后可拆分问题重新检索。取消不会确认任何指标。

首次检索时，短语命中位置超过 4096 个、单组可读候选超过 64 个、去除被可读长词覆盖的短词后仍匹配超过 128 个不同的可读指标或各冲突组合计超过 128 个候选项（链式交叉按命中位置计数）时，工具返回 `METRIC_CANDIDATE_LIMIT_EXCEEDED`，请缩小范围或使用完整 key。用户选择后，沿用首次查询的 session 通过 `confirm_metric_choice` 工具确认。将当前组的 `metadata.choiceId` 原样传入 `choice_id`，每次切换组都要使用新标识。重读时保留原始 `hint`，以便复核当前权限下的所有命中并优先展示用户提到的维度。

```bash
data-agent-cli tools call confirm_metric_choice --session-id analysis-1 --json \
  --input '{"choice_id":"<当前组的 choiceId>","metric_key":"average_order_value"}'
data-agent-cli tools call get_metric_caliber --session-id analysis-1 --json \
  --input '{"datasource_id":1,"metric_key":"average_order_value","hint":"上个月的客单价"}'
```

如果当前 CLI 的 `tools confirm-metric` 不支持 `--choice-id`，使用上面的通用工具命令。支持该参数时也可使用 `data-agent-cli tools confirm-metric average_order_value --choice-id '<当前组的 choiceId>' --session-id analysis-1 --json`。返回的 `value` 对应 `confirm_metric_choice` 的 `metadata.confirmed`。

`metadata.confirmed=false` 表示本次选择未生效。用原始 `hint` 重新检索，省略 `metric_key`，仅在 `AMBIGUOUS` 时再次选择指标。`metadata.confirmed=true` 后仍须按所选 key 重读到 `RESOLVED`，才能继续执行查询。外部应用负责记录实际用户选择，不能把模型推测当成用户确认。

在同一会话、同一数据源下，检索要输出的指标并取得 `RESOLVED` 后，调用 `query_metrics`。例如查询 2026 年 3 月的客单价，结束日不包含在区间内。

```bash
data-agent-cli tools call query_metrics --session-id analysis-1 --json \
  --input '{"datasource_id":1,"metric_keys":["average_order_value"],"time_range":{"start":"2026-03-01","end":"2026-04-01"}}'
```

CLI 会先解析 `--input` 中的 JSON。超出 JavaScript 安全整数范围的 ID 或高精度小数可能被舍入，重复字段只保留最后一个值。需要保留数字原文或检查重复字段时，请直接向 `POST /agent/tools/query_metrics` 发送原始 JSON，并沿用读取口径时的 `X-Session-Id`。

口径发生变化时重新检索。结果的 `metadata.metricFormats` 按指标 key 提供已配置的结果类型、单位和币种。指标结果已应用倍率，百分比以比值返回，仅展示时乘以 100。若口径无法执行，向用户说明原因。跨表维度和筛选字段写成 `表名.字段名`，执行指标时必须能确定唯一可用的关联方案。

多表查询以指标来源表为 `table_name`，表和普通视图均可。省略 `target_tables` 或传空数组只返回结构；指定目标时，JOIN 候选 JSON 嵌在结果 `text` 的 `JOIN plans:` 后，包含中间表、完整字段配对、基数和阻断原因。最多传 5 个目标，每目标最多 3 跳，最终最多返回 3 个候选。仅采用 `joinPolicyStatus=ALLOWED` 的方案，继续读取中间表及其他参与表结构，结合业务口径选择路径。`truncated=true` 或 `NOT_FOUND_WITHIN_LIMITS` 不代表全局没有其他关联；实际 SQL 仍会重新授权和校验。详细规则见 [语义层文档](semantic-layer.md#4-agent-使用方式)。

`tools call` 支持 `--session-id`、`--json`、`--base-url`、`--token`、`--timeout` 和 `--verbose`；多数据源时须在 `--input` 的 JSON 中传 `datasource_id`。

可使用 `data-agent-cli check-update` 主动检查 npm 最新 CLI 版本以及当前服务端的 `minVersion`/`features`；服务端已不支持当前 CLI 时命令返回非零退出码并提示升级。CLI 自动更新检查可通过 `DATAAGENT_NO_UPDATE_CHECK=1` 关闭。

需要获取 `query_metrics` 或 `preview_data` 返回的完整有界快照时，使用相同 session 执行：

```bash
RESULT_ID="替换为查询返回的结果标识"
data-agent-cli export-result "$RESULT_ID" --session-id analysis-1 --output result.csv
```

该命令调用 PAT 接口 `GET /agent/results/{resultId}/export`（同样需要 `User-Agent` 客户端版本和 `X-Session-Id`），只读取已有快照并按既有 CSV 规则流式返回 `text/csv`，不重新执行 SQL。它会重新校验当前用户、会话归属、来源表列权限、导出权限和未截断状态；`truncated=true` 的快照会被拒绝。CLI 将响应流写入本地文件并在失败或中断时清理临时文件，不打印 CSV 内容。需要进一步分析时，由外部 Agent 在本地终端运行 Python 脚本读取导出的 CSV，只输出必要汇总结果。

需要检查数据源连接或读取指标依赖时，在维护目录中查找相应操作，例如 `datasource.testExisting` 和 `metric.dependencies`。操作是否可用以当前服务返回的目录和用户权限为准。

### 语义层维护操作

语义层维护使用独立入口，不能通过 `tools call` 调用。使用具备语义层维护范围的 PAT：

```bash
data-agent-cli maintenance skill
data-agent-cli maintenance list
data-agent-cli maintenance describe datasource.create
data-agent-cli maintenance call datasource.create --input @datasource.json
```

`maintenance list` 返回操作名、说明和读写属性。调用前用 `maintenance describe <name>` 核对参数。写操作需先向用户说明影响并取得确认。密码等敏感参数使用文件或 stdin 输入，不写入命令历史、日志或回复。

例如新建数据源时，先通过 `datasource.driver.list` 查找可用驱动，按 `datasource.create` 的参数说明填写 `driverId`（默认内置 MySQL 为 `-1`，实际以内置驱动配置和 `datasource.driver.list` 返回为准）和连接信息。创建成功的数据源默认停用，确认后再用 `datasource.activate` 启用。

直接调用 REST 时，使用 `GET /agent/maintenance/operations` 获取目录，`GET /agent/maintenance/operations/{name}` 获取定义，再向 `POST /agent/maintenance/operations/{name}` 提交一个扁平 JSON 对象，路径、查询和请求体参数放在同一层。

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

也可以设置 `DATAAGENT_SESSION_ID`。未提供时使用默认会话。CLI 将会话标识放入 `X-Session-Id`。外部调用按用户和会话分组，调用方自行保存上下文和编排工具。多数据源时显式传 `datasource_id`。

指标口径查找、用户确认、重读、查询和结果导出须保持同一 session；不同分析使用不同 session。DSH 插件使用 `dsh-<agentId>` 作为上述外部 session 标识。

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
- 受保护的接口和 `/agent/public/skill` 必须通过 `User-Agent` 提供合法的客户端版本；客户端低于后端最低版本时会被拒绝并提示升级。
- 工具内部仍会重新检查功能权限、数据源权限、表白名单和隐藏列。
- CLI 不保存明文 Token 到日志或错误信息。
- 配置文件以 0600 权限创建；Windows 的权限语义不同，应通过用户目录的访问控制保护本地配置。
- DSH 插件的 PAT 保存在插件配置（secret 字段）或 `DATAAGENT_TOKEN` 环境变量中，不在日志、工具描述或助手回复中输出。
- 问数范围允许调用问数工具和导出未截断快照。语义层维护范围可用于修改配置，按实际需要授予。
- `preview_data` 只允许 SELECT，不替代数据库自身的只读账号约束。
