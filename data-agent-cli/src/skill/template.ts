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

import { VERSION } from '../version.js';

export const AGENT_SKILL_TEMPLATE = `---
name: data-query
author: MaloneTalk
version: ${VERSION}
description: Query DataAgent datasources, tables, schemas, metrics, and SELECT results with data-agent-cli. Use when the user asks to explore data, inspect tables or metric definitions, check table relationships, or generate and preview SQL analysis through DataAgent.
---

# DataAgent 问数 Skill

当用户提出以下需求时调用本 Skill：

- 查看有哪些数据源、领域、表、字段或指标
- 查询表结构、指标口径或表之间的关联关系
- 生成或执行 SELECT 查询并查看数据预览
- 围绕同一分析会话继续追问，或在多个指标候选中确认目标指标

使用前如环境中没有 \`data-agent-cli\`，先询问用户是否允许通过 npm 全局安装（需要 Node.js 20 或更高版本）；用户允许后再执行：

\`\`\`bash
npm install -g @malone-talk/data-agent-cli
\`\`\`

用户不允许或不想安装时，等待用户自行安装后再继续，不要擅自执行全局安装。

然后执行：

\`\`\`bash
data-agent-cli skill
\`\`\`

该命令会输出完整的认证、工具发现、问数流程、参数规则、session 和错误处理指南；未登录时会提示向用户询问 Base URL 和 PAT，并由 Agent 执行 \`data-agent-cli auth login\`。
`;
