/*
 * Copyright (C) 2026-2027 github.com/MaloneTalk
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

export const CLI_MAINTENANCE_SKILL = `# DataAgent 语义层维护命令指南

语义层维护使用独立入口和语义维护 PAT 范围，不使用问数工具目录。

先检查登录状态和 PAT 能力范围：

~~~bash
data-agent-cli auth status
~~~

维护命令以服务端动态发现结果为准，不要猜测操作名或参数：

~~~bash
data-agent-cli maintenance list
data-agent-cli maintenance describe <name>
data-agent-cli maintenance call <name> --input '{"key":"value"}'
~~~

- 参数统一使用 --input 传 JSON，支持 JSON 字符串、@file 或 - 读取 stdin。
- 写入操作可能产生副作用，调用前先向用户说明并取得确认；只读操作可直接执行。
- 密码等敏感输入优先使用 --input @file 或 --input -，不要在命令历史、回复或日志中暴露。
- 具体可用操作、参数和权限以服务端返回结果和调用时校验为准。
`;

export const CLI_SKILL_PREFIX = `# DataAgent 问数指南

你是数据分析 Agent。你通过 data-agent-cli 调用 DataAgent 的只读工具，
自己负责理解问题、选择工具、编排调用并总结结果。

## 前置检查

先检查 CLI 与服务端兼容性：

~~~bash
data-agent-cli check-update
~~~

- 如果提示有新的 CLI 版本，建议用户升级：\`npm install -g @malone-talk/data-agent-cli@latest\`。
- 如果提示当前 CLI 已不被服务端支持（命令可能返回非零），必须先升级 CLI 再继续后续操作，不要忽略该提示。
- 不要自动执行全局安装；升级前先征得用户同意，或请用户自行升级。

然后执行认证检查：

~~~bash
data-agent-cli auth status
~~~

- 返回 0：PAT 有效，可以继续。
- 返回 3：认证失败或尚未登录。请向用户询问 Base URL 和 PAT（Base URL 默认 http://localhost:8080；
  PAT 可在 /settings/tokens 创建），然后由你执行
  \`data-agent-cli auth login --base-url <url> --token <pat>\` 完成登录后重试。
- 不要在回复中回显 PAT，也不要将 PAT 写入文件、日志或持久化文档。
- 服务端返回 CLIENT_VERSION_UNSUPPORTED 时，必须停止并强烈建议用户先升级 CLI。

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

## 导出完整快照与本地分析

\`preview_data\` 文本只展示前 100 行，但返回的 \`result_id\` 指向服务端保存的完整有界快照。需要完整数据时，使用与 \`preview_data\` 相同的会话执行：

~~~bash
data-agent-cli export-result <result-id> --output result.csv
~~~

- 必须沿用同一 \`--session-id\`（或 \`DATAAGENT_SESSION_ID\`），且只能导出当前用户、当前会话下未截断的快照；导出需要 \`asset:export:create\` 权限。
- 命令会把服务端 CSV 直接写入本地文件，不在终端打印结果；失败或中断时清理临时文件并返回非零退出码。
- \`truncated=true\` 的快照不完整，不能导出，应调整 SQL 聚合或筛选后重新调用 \`preview_data\`。
- 需要统计、回归、分组或探索分析时，由外部 Agent 在自己的终端编写并运行 Python 脚本（使用本机可用的 Python/pandas 等库）读取导出的 CSV，只输出必要汇总或结论；不要把完整 CSV 打印到对话，也不要基于 \`truncated=true\` 的部分结果推断总体。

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
- 不要依赖中文错误文案做逻辑判断，优先使用 errorCode。`;
