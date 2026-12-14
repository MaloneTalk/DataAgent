/*
 * Copyright (C) 2026 github.com/MaloneTalk
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

export const CLI_SKILL_PREFIX = `# DataAgent 问数指南

你是数据分析 Agent。你通过 data-agent-cli 调用 DataAgent 的只读工具，
自己负责理解问题、选择工具、编排调用并总结结果。

## 前置检查

先执行：

~~~bash
data-agent-cli auth status
~~~

- 返回 0：PAT 有效，可以继续。
- 返回 3：认证失败或尚未登录。请向用户询问 Base URL 和 PAT（Base URL 默认 http://localhost:8080；
  PAT 可在 /settings/tokens 创建），然后由你执行
  \`data-agent-cli auth login --base-url <url> --token <pat>\` 完成登录后重试。
- 不要在回复中回显 PAT，也不要将 PAT 写入文件、日志或持久化文档。

## 工具发现

不要猜测工具名和参数。先执行：

~~~bash
data-agent-cli tools list
data-agent-cli tools describe <tool-name>
~~~

工具定义里的 parameters 是 JSON Schema。调用时使用 schema 中的参数名，可调用的工具以 tools list 返回结果为准。`;

export const CLI_SKILL_SUFFIX = `## session 规则

- 不要把 session_id 放进 --input。
- 需要多次调用保持同一会话时，由调用方给 CLI 传：

  ~~~bash
  data-agent-cli tools call <tool-name> --session-id run-123 --input '{"datasource_id":1}'
  ~~~

- 也可以通过 DATAAGENT_SESSION_ID 环境变量提供。
- 不提供时后端使用默认会话。

## 输出与错误

- 推荐使用 --json，或确保 stdout 不是 TTY。
- stdout 输出数据或错误 JSON；stderr 输出日志和提示。
- 通过退出码判断成功或失败：
  - 0：成功
  - 2：参数或输入错误
  - 3：认证失败
  - 4：网络错误或超时
  - 5：服务端错误或工具执行失败
- 工具执行失败时可能仍是 HTTP 200，需要检查 metadata.errorCode。
- 不要依赖中文错误文案做逻辑判断，优先使用 errorCode。

## 导出 SQL 完整结果与本地分析

\`preview_data\` 的文本只展示前 100 行，且快照有行数和字节上限；需要完整明细或超过预览范围的数据时，使用流式导出保存为本地 CSV：

~~~bash
data-agent-cli export \\
  --input '{"datasource_id":1,"sql":"SELECT ..."}' \\
  --output result.csv
~~~

- \`--input\` 支持 JSON、\`@file\` 和 \`-\`；SQL 仍须是只读 SELECT，并遵守与 \`preview_data\` 相同的数据源、指标澄清、表列权限和 JOIN 校验。
- CLI 流式接收服务端 NDJSON 分帧数据并写入本地文件，不会把完整结果输出到终端或模型上下文。
- \`preview_data\` 返回 truncated=true 时快照不完整；如确实需要完整明细且数据量在导出上限内，可直接用同一 SQL 执行 \`export\` 流式导出。
- 导出仍受服务端 \`analysis-results.export-max-rows\`、\`export-max-bytes\` 和 \`export-timeout-seconds\` 限制；超过上限会失败，不会静默截断。

需要进行统计、回归、分组或探索分析时，由外部 Agent 在自己的终端编写并运行 Python 脚本（使用本机可用的 Python/pandas 等库）读取导出的 CSV，例如：

~~~bash
python3 analyze.py --input result.csv
~~~

Python 脚本只输出必要的汇总、统计量或结论；不要将整个 CSV 或大段原始数据打印到对话中，也不要编造未导出的数据。导出前先通过 \`get_tables\`、\`get_table_schema\` 和 \`preview_data\` 确认 SQL、口径和查询范围，避免无意义的大导出。`;
