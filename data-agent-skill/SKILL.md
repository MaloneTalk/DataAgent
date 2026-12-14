---
name: data-query
description: A skill for querying database tables and generating SQL queries based on table schemas.
---

# DataAgent CLI 问数 Skill

通过 `data-agent-cli` 调用 DataAgent 的只读工具，由外部 Agent 理解问题、编排调用并总结结果。适用于数据源发现、语义表查询、表结构和指标口径查询，以及 SELECT 分析；写操作、文件导出、报告和 Python 不在外部工具范围内。需要追问或确认指标时，由外部 Agent 向用户提问，CLI 不运行聊天循环。

## 安装与配置

需要 Node.js 20 或更高版本：

```bash
npm install -g @malone-talk/data-agent-cli
```

在 DataAgent 的「API 访问令牌」页面（`/settings/tokens`）创建 PAT，然后登录：

```bash
data-agent-cli auth login
```

默认 Base URL 是 `http://localhost:8080`。服务部署在其他地址时：

```bash
data-agent-cli auth login --base-url https://dataagent.example.com
```

Token 优先级为 `--token` > 配置文件 > `DATAAGENT_TOKEN`。尚未登录或认证失败时，向用户询问 Base URL（默认 `http://localhost:8080`）和 PAT（可在 `/settings/tokens` 创建），然后由 Agent 执行 `data-agent-cli auth login --base-url <url> --token <pat>` 完成登录；不要在回复中回显 PAT，也不要将其写入文件、日志或持久化文档。

执行认证检查，再发现工具和参数：

```bash
data-agent-cli auth status
data-agent-cli tools list
data-agent-cli tools describe get_tables
```

认证失败或返回 3 时，按上面的方式询问 Base URL 和 PAT 并代为执行登录后重试。不要猜测工具名、参数名或字段名，以返回的 JSON Schema 为准。

## 推荐问数流程

先发现数据源、领域与表，指标场景先查口径，再以指标来源表读取结构和关联路径，最后执行 SELECT 并总结结果：

```bash
data-agent-cli tools call get_datasources --input '{}'

data-agent-cli tools call get_domains \
  --input '{"datasource_id":1}'

data-agent-cli tools call get_tables \
  --input '{"datasource_id":1,"domains":["sales"]}'

data-agent-cli tools call get_metric_caliber --session-id analysis-1 --json \
  --input '{"datasource_id":1,"hint":"上个月的客单价"}'

data-agent-cli tools call get_table_schema --session-id analysis-1 --json \
  --input '{"datasource_id":1,"table_name":"orders","target_tables":["customers","regions"]}'

# 按选定方案逐一读取其他参与表，包括中间表；此处以 customers 为例
data-agent-cli tools call get_table_schema --session-id analysis-1 --json \
  --input '{"datasource_id":1,"table_name":"customers"}'

data-agent-cli tools call preview_data --session-id analysis-1 --json \
  --input '{"datasource_id":1,"sql":"SELECT ..."}'
```

工具参数通过 `--input` 传 JSON。多数据源时必须指定 `datasource_id`，只有一个可选数据源时可省略；不同数据源的同名表不能混用。不要把示例中的省略 SQL 直接作为查询提交。

`preview_data` 只执行 SELECT，展示最多 100 行、16000 字符的预览，并返回完整有界结果的 `result_id`。`analysis-results.max-rows` 默认 10000 行、硬上限 50000 行；只显示前 100 行不等于快照被截断。检查结果的 `truncated`：为 `true` 时快照不完整，应调整 SQL 范围或聚合后重新查询，不能作为 Python、图表、报告或导出的完整输入。不要只根据预览行计算全量统计。

REST / CLI 只开放 `get_datasources`、`get_domains`、`get_tables`、`get_table_schema`、`get_metric_caliber`、`preview_data` 这 6 个工具。Python 分析、图表、报告和 CSV 下载在内置聊天使用：`execute_python(result_id, code)` 读取未截断的完整快照；`export_table(result_id, title)` 直接导出已有未截断查询或 Python 结果，最多 10000 行，不接收 SQL 或数据源参数，也不重新查询数据库。这些聊天工具不对 REST / CLI 暴露。

内置聊天的 Python 结果不超过 100 行且完整文本不超过 16000 字符时完整展示，不截单元格；否则自动导出完整文件，只返回摘要与下载链接。自动导出需要 `asset:export:create`，缺少权限时返回错误，不会用部分行代替完整结果。外部 Agent 应说明这一能力边界，引导用户使用内置聊天。

## 指标查询与用户确认

`get_metric_caliber` 的 `metric_key` 精确查询稳定 key，`hint` 按名称、别名或整句问题查找；同时传入时 key 优先。例如：

```bash
data-agent-cli tools call get_metric_caliber --session-id analysis-1 --json \
  --input '{"datasource_id":1,"metric_key":"average_order_value"}'
```

检查 `metadata.lookupStatus`：

- `RESOLVED`：可以使用完整口径。
- `AMBIGUOUS` 且 `requiresClarification=true`：展示候选 key 和口径差异，等待用户明确选择，不能默认取第一名。服务端在澄清完成前阻止当前会话执行数据操作。
- `AMBIGUOUS` 且 `requiresClarification=false`：多个独立指标，按名称分别查询，不要求用户二选一。
- `NOT_FOUND`：请用户补充名称或 key，不能自动套用建议项。

用户选择后，沿用首次查询的 session 确认并重读：

```bash
data-agent-cli tools confirm-metric average_order_value --session-id analysis-1
data-agent-cli tools call get_metric_caliber --session-id analysis-1 --json \
  --input '{"datasource_id":1,"metric_key":"average_order_value"}'
```

确认结果 `value=false` 表示候选或其依赖定义已变化，需重新查询并请用户再次选择；`value=true` 后仍须重读到 `RESOLVED`，才能继续执行 SQL。确认必须代表实际用户选择，不能由模型自行决定。

直接使用 REST 时，确认入口为 `POST /agent/metric-choice`，请求体 `{"metricKey":"average_order_value"}`，沿用同一 `X-Session-Id`；确认结果位于响应的 `data.value`。

## 多表关联

`get_table_schema` 支持表和普通视图，省略 `target_tables` 或传空数组只查结构。多表场景以指标来源表为 `table_name`，最多传 5 个目标，每个目标最多 3 跳，最终最多返回 3 个候选方案。JOIN 候选 JSON 位于结果 `text` 的 `JOIN plans:` 后。

仅采用 `joinPolicyStatus=ALLOWED` 的方案，结合关系备注和指标口径选择路径，有业务歧义时先询问用户。读取选定方案的所有参与表结构，包括中间表，按完整配对字段及口径选择 INNER/LEFT JOIN。`truncated=true` 或 `NOT_FOUND_WITHIN_LIMITS` 不代表全局不存在其他关联；实际 SQL 仍会重新授权和校验。不要用 `SUM(DISTINCT 金额)` 掩盖重复计数。

## 派生指标与依赖口径

口径解析成功时，`get_metric_caliber` 的 `text` 返回业务属性、已配置的来源表、派生公式及各依赖的完整定义；`metadata.metrics` 仅是指标引用简表。公式中的 `metric.key` 引用子指标的标准结果。按各自过滤、时间字段、目标区间和分组重新聚合，子指标倍率只应用一次，再组合派生结果；不要直接把 `metric.key` 当成物理列提交 SQL。

定义不等于计算结果，须通过 `preview_data` 获取真实结果。去重计数、比率和快照不可直接累加每日值，零分母和缺失值按口径处理，不把 `NULL` 自动当成 `0`。百分比先按比值计算，展示时再乘 100。

数据源检查、表关系图和指标图由 Web 管理界面提供，PAT 不可调用 `/api/**`。受限用户读取指标拆解图时，须配置可验证的来源表，并具备整个依赖涉及的表列授权。

## Session 与输出

需要多次调用属于同一分析时，传入 `--session-id`，或设置 `DATAAGENT_SESSION_ID`。指标查询、用户确认、重读和后续 SQL 从首次调用起保持同一 session；不同分析使用不同 session。该标识不创建 Web 聊天历史，也不保存模型推理上下文。

Agent 调用时建议使用 `--json`，或确保 stdout 不是 TTY。stdout 输出数据或错误 JSON，stderr 输出日志。

退出码：

```text
0  成功
2  参数、输入或配置错误
3  认证失败
4  网络错误或超时
5  服务端错误或工具执行失败
```

工具执行失败时可能仍返回 HTTP 200，需要检查 `metadata.errorCode`，不要依赖中文错误文案判断。

## 获取更多说明

```bash
data-agent-cli skill
```

该命令需要本地已登录，未登录时会提示先执行 `auth login`。登录后从当前配置的 Base URL 获取服务端指南片段，并与 CLI 本地的认证、工具发现、session 和错误处理约定拼接；公开指南接口不校验 PAT，但需要能访问服务。服务端不可用时仍会显示本地部分并提示排查。工具名与参数以 `tools list` 和 `tools describe <tool-name>` 返回的定义为准。
