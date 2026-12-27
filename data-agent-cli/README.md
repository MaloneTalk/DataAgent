# data-agent-cli

通过 PAT 调用 DataAgent 问数工具和语义层维护操作的命令行客户端。

需要 Node.js 20 或更高版本。

## 安装

```bash
npm install -g @malone-talk/data-agent-cli
```

## 创建 PAT

在浏览器中打开 DataAgent，进入 **API 访问令牌** 页面（`/settings/tokens`），选择令牌能力范围（问数、语义层维护，或同时选择两者），创建令牌并复制。Token 只会显示一次。

## 登录

```bash
data-agent-cli auth login
```

也可以直接传入 Token：

```bash
data-agent-cli auth login --token pat_xxx
```

交互式终端会显示当前 Base URL 和脱敏 PAT 前缀，可直接修改或回车保留。`auth login` 会调用 `GET /agent/health` 校验 Token，成功后把 Token 和 Base URL 保存到本地配置。CLI 请求通过 `User-Agent: data-agent-cli/<version>` 携带版本，低于服务端最低版本时会被拒绝并提示升级。

```bash
data-agent-cli auth status
data-agent-cli auth logout
```

默认 Base URL 是 `http://localhost:8080`。

## 工具

```bash
data-agent-cli tools list
data-agent-cli tools describe get_tables
```

使用 JSON 输入调用工具：

```bash
data-agent-cli tools call get_domains --input '{"datasource_id":1}'

data-agent-cli tools call get_tables \
  --input '{"datasource_id":1,"domains":["sales"]}' \
  --json
```

`--input` 也支持文件或 stdin：

```bash
data-agent-cli tools call preview_data --input @query.json
printf '{"datasource_id":1}' | data-agent-cli tools call get_domains --input -
```

### 导出已有快照为 CSV

`preview_data` 返回的 `result_id` 指向服务端保存的完整有界快照，终端预览只展示前 100 行。需要完整数据时，沿用相同 session 导出为本地 CSV：

```bash
data-agent-cli export-result <result-id> --output result.csv
```

- 仅支持当前用户、当前会话下的未截断快照，`truncated=true` 会被拒绝；需要 `asset:export:create` 权限。
- CLI 直接把返回的 CSV 写入本地文件，先写临时文件再原子重命名，失败或中断时清理临时文件；不会把 CSV 内容打印到终端。
- 需要进一步统计或探索分析时，由外部 Agent 在本地终端编写并运行 Python 脚本（使用本机可用的 Python/pandas 等库）读取导出的 CSV，只输出必要汇总结果。

`preview_data` 只支持 SELECT，展示最多 100 行且不超过 16000 字符的预览，并返回 `result_id`。服务端保存完整有界结果，`analysis-results.max-rows` 默认 10000 行、硬上限 50000 行；预览省略后续行不等于快照被截断。

检查结果的 `truncated`：为 `true` 时快照不完整，应调整 SQL 的范围或聚合后重新查询。需要完整数据时，通过 `data-agent-cli export-result` 导出当前会话的未截断快照；`truncated=true` 的结果不能导出。

可用工具及参数以 `data-agent-cli tools list` 和 `tools describe <tool-name>` 返回结果为准。多数据源时显式传 `datasource_id`；表与普通视图共用语义和授权；多表查询按指标粒度确定主表，通过 `get_table_schema` 的 `target_tables` 同时获取主表字段和候选路径，再读取其他参与表结构。

创建 PAT 需要 `access:pat:manage`，工具执行仍要求所属用户具备 schema、SQL 或指标权限及目标表列授权。完整权限及直接 REST 调用说明见[外部接入指南](../docs/external-agent.md)。

## Agent 指南

从当前配置的服务端获取面向外部 Agent 的 Markdown 使用指南：

```bash
data-agent-cli skill
```

该命令需要本地先完成登录（或设置 `DATAAGENT_TOKEN`），否则会提示 Agent 向用户询问 Base URL 和 PAT 并执行 `auth login --base-url <url> --token <pat>`；公开指南接口本身不校验 PAT，但需要能访问 Base URL，支持 `--base-url`、`--timeout` 和 `--verbose`。认证检查、工具发现、session 与输出约定由 CLI 本地提供，服务端提供推荐问数流程与工具参数说明并拼接输出；登录后服务端不可用时仍会输出本地部分并提示检查网络或联系管理员。

输出可保存到外部 Agent Skill 目录的 `SKILL.md` 模板：

```bash
data-agent-cli skill-template
```

该命令不需要登录或访问网络。

## 语义层维护

语义层维护使用独立的入口和 PAT 能力范围，与问数工具目录隔离。可先查看维护指南和当前服务端动态发现的操作：

```bash
data-agent-cli maintenance skill
data-agent-cli maintenance list
data-agent-cli maintenance describe semantic.table.update
data-agent-cli maintenance call semantic.table.update --input @update.json
```

维护操作列表、参数结构和描述由服务端带 `@CliOperation` 注解的接口动态提供，新增维护能力无需重新发布 CLI。写操作带有副作用，调用前需由宿主 Agent 向用户说明并取得确认；密码等敏感输入优先使用 `--input @file` 或 `--input -`，不要在命令历史、回复或日志中暴露。实际能否调用取决于 PAT 是否具备语义层维护范围以及用户当前角色权限。

## Session 与 Trace

通过 `--session-id` 让多次调用属于同一个业务会话：

```bash
data-agent-cli tools call get_tables \
  --session-id run-123 \
  --input '{"datasource_id":1,"domains":["sales"]}'
```

也可以设置 `DATAAGENT_SESSION_ID`。

CLI 会自动发送 W3C `traceparent`。同一 session 在 30 分钟空闲窗口内复用同一个 traceId。

`--session-id` 作为 `X-Session-Id` 发送，用于外部调用上下文及 trace 分组；它不会创建 Web 聊天会话，也不保存或自动续接模型推理历史。

## 配置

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

环境变量：

```text
DATAAGENT_TOKEN
DATAAGENT_BASE_URL
DATAAGENT_SESSION_ID
DATAAGENT_NO_UPDATE_CHECK
TRACEPARENT
```

Token 优先级：`--token` > 配置文件 > `DATAAGENT_TOKEN`。

交互式终端执行 `auth login` 时，会显示当前 Base URL 和脱敏后的 PAT 前缀（没有 PAT 时必须输入），回车保留当前值，输入新内容则覆盖。非交互式终端保持 `--token`、`DATAAGENT_TOKEN` 或报错的逻辑，不读取配置中的 Token。部署到其他地址时使用 `auth login --base-url https://dataagent.example.com --token pat_xxx` 保存服务根地址，不追加 `/api`。配置加载器会填入默认 Base URL，因此建议显式保存地址，不依赖 `DATAAGENT_BASE_URL` 覆盖已加载配置。

## 输出

- 交互式终端：输出人类可读文本或表格
- `--json` 或 stdout 非 TTY：输出 JSON
- `--json` 模式下错误也以 JSON 输出到 stdout
- 日志、进度、警告和 `--verbose` 详情输出到 stderr
- 工具内部失败也可能收到 HTTP 200；CLI 检查结果中的 `metadata.errorCode`，并以退出码 `5` 结束
- CLI 会在可用时检查 npm 上的最新版本并在 stderr 提示升级；设置 `DATAAGENT_NO_UPDATE_CHECK=1` 可关闭检查。服务端拒绝当前 CLI 版本时会返回 `CLIENT_VERSION_UNSUPPORTED` 并附带升级命令

### 主动检查版本与兼容性

```bash
data-agent-cli check-update
```

该命令主动查询 npm 最新版本和当前服务端的 `minVersion`/`features`，输出当前 CLI 版本、可用更新以及服务端是否支持当前 CLI。若服务端已不支持当前 CLI，命令返回非零退出码并给出升级命令；支持 `--base-url`、`--timeout`、`--json` 等通用参数。

退出码：

```text
0  成功
2  参数、输入或配置错误
3  认证或授权失败
4  网络错误或超时
5  服务端错误或工具执行失败
```

## 开发

```bash
npm ci
npm run lint:check
npm run format:check
npm run build
npm test
```

开发版（版本包含预发布后缀）支持 `--user-agent <value>` 覆盖请求头，用于调试服务端按客户端返回不同内容。例如模拟 DSH：

```bash
data-agent-cli tools list --json \
  --user-agent "data-agent-dsh/0.9.0 data-agent-cli/1.0.4-dev"
data-agent-cli skill \
  --user-agent "data-agent-dsh/0.9.0 data-agent-cli/1.0.4-dev"
```

模拟 DSH 时 `skill` 只输出服务端返回的 DSH 指南，不拼接 CLI 本地说明；正式版本不提供该调试参数。

## 指标精确查询与澄清

使用 `get_metric_caliber` 检索指标。已知 key 时传 `metric_key`，否则通过 `hint` 提供指标名、别名或原问题。一次分析沿用同一 `--session-id` 和数据源。

`metadata.lookupStatus` 为 `AMBIGUOUS` 时，向用户展示当前组候选及差异，等待明确选择。将本组的 `metadata.choiceId` 原样传给 `--choice-id`。以下示例假设用户在第一步后选择了 `paid_sales`。

```bash
data-agent-cli tools call get_metric_caliber --session-id analysis-1 --json --input '{"datasource_id":1,"hint":"上个月的销售额"}'
data-agent-cli tools confirm-metric paid_sales --choice-id '<当前组的 choiceId>' --session-id analysis-1
data-agent-cli tools call get_metric_caliber --session-id analysis-1 --input '{"datasource_id":1,"metric_key":"paid_sales","hint":"上个月的销售额"}'
```

如果当前 CLI 的 `tools confirm-metric` 不支持 `--choice-id`，在同一会话使用通用工具命令。仅传 key 无法确认。便捷命令的 JSON 字段 `value` 对应通用工具的 `metadata.confirmed`。

```bash
data-agent-cli tools call confirm_metric_choice --session-id analysis-1 --json \
  --input '{"choice_id":"<当前组的 choiceId>","metric_key":"paid_sales"}'
```

JavaScript 和 TypeScript 调用使用 `client.confirmMetricChoice(metricKey, choiceId, signal?)`。第二个参数必须是当前组的 `choiceId`，可选的 `AbortSignal` 放在第三个参数。

- 确认成功后用选定的 key 和原始 `hint` 重读。若仍为 `AMBIGUOUS`，展示新组候选并使用新 `choiceId` 确认。
- 确认返回 `false` 或出现 `restartRequired=true`，仅带原始 `hint` 重新检索。仅在 `AMBIGUOUS` 时再次选择指标。
- 遇到 `CANCEL_REQUIRED` 或在 `REREAD_REQUIRED`、`restartRequired=true` 时找不回原始 `hint`，请用户决定是否放弃本轮。用户同意后在原会话用 `tools call confirm_metric_choice` 提交 `{"choice_id":"<当前的 choiceId>","cancel":true}`，省略 `metric_key`。等 `metadata.cancelled=true` 后再缩小范围重新检索。
- `REREAD_REQUIRED` 时将 `confirmedMetricKey` 作为 `metric_key`，带上原始 `hint` 重读。
- 取得 `RESOLVED` 后，使用 `items` 中的指标 key 调用 `query_metrics`。未命中的建议不能直接用于查询。
