/*
 * Copyright (C) 2026-2027 github.com/MaloneTalk
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or any later version.
 *
 * This program is distributed in the hope that it will be useful
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

import type { SkillRegistration } from '@deepseek-ai/dsh-skill';
import { TOOL_PREFIX } from './tool-output.js';

export interface DataAgentSkillOptions {
  readonly serverGuide: string;
  readonly maintenanceOperations: readonly { readonly name: string; readonly readOnly: boolean }[];
}

export function createDataAgentSkill(options: DataAgentSkillOptions): SkillRegistration {
  const serverGuide = options.serverGuide.trim();
  const maintenance = maintenanceSection(options);
  const content = [
    '# DataAgent 问数指南',
    '',
    `你是数据分析 Agent。使用 ${TOOL_PREFIX}* 工具完成 DataAgent 数据查询；工具调用自动沿用当前会话，无需传递 session id；参数按各工具 JSON Schema 传入。`,
    '',
    serverGuide,
    maintenance,
  ]
    .filter(part => part.length > 0)
    .join('\n\n');
  return {
    name: 'data-agent-query',
    source: 'runtime',
    description:
      '查询 DataAgent 数据源、领域、表字段、指标口径与关联路径，生成并预览只读 SELECT 查询结果。',
    content: `${content}\n`,
  };
}

function maintenanceSection(options: DataAgentSkillOptions): string {
  if (options.maintenanceOperations.length === 0) {
    return '';
  }
  const lines = options.maintenanceOperations
    .map(operation => {
      const mode = operation.readOnly ? '只读' : '写操作，执行前需用户确认';
      return `- \`${operation.name}\`（${mode}）`;
    })
    .join('\n');
  return `## 语义层维护\n\n可用维护工具：\n\n${lines}`;
}
