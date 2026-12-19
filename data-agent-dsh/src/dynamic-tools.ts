/*
 * Copyright (C) 2026 github.com/MaloneTalk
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

import { ToolArgsError, isPlainJsonRecord } from '@deepseek-ai/dsh-tools';
import type { ToolDefinition } from '@deepseek-ai/dsh-tools';
import type { AgentToolVo, CliOperationVo } from '@malone-talk/data-agent-cli';
import { DataAgentService } from './service.js';
import {
  CONFIRM_METRIC_TOOL,
  EXPORT_RESULT_TOOL,
  RAW_TOOL_RESULT_OUTPUT,
  TOOL_PREFIX,
  toAnyResultValue,
  toResultValue,
} from './tool-output.js';

export interface DynamicToolSet {
  readonly tools: ToolDefinition[];
  readonly writeOperations: ReadonlyMap<string, string>;
  readonly rewriteText: (text: string) => string;
}

type QueryCatalogItem = AgentToolVo & { readonly clientName?: string };
type OperationCatalogItem = CliOperationVo & { readonly clientName?: string };

export function createDynamicTools(
  service: DataAgentService,
  queryCatalog: readonly QueryCatalogItem[],
  maintenanceCatalog: readonly OperationCatalogItem[],
): DynamicToolSet {
  const usedNames = new Set<string>([EXPORT_RESULT_TOOL]);
  const replacements = new Map<string, string>([
    ['data-agent-cli export-result', EXPORT_RESULT_TOOL],
    ['ask_user', 'ask_user_question'],
    ['confirm_metric_choice', CONFIRM_METRIC_TOOL],
    ['tools confirm-metric <metric-key>', CONFIRM_METRIC_TOOL],
    ['工具参数统一通过 --input 传 JSON', '工具参数按各工具 JSON Schema 传入'],
    ['沿用同一 --session-id', '沿用同一会话'],
  ]);

  const queryEntries = [...queryCatalog]
    .sort((left, right) => left.name.localeCompare(right.name))
    .map(remote => {
      const name = uniqueName(
        remote.clientName ?? `${TOOL_PREFIX}${sanitizeName(remote.name)}`,
        usedNames,
      );
      replacements.set(remote.name, name);
      return { remote, name };
    });

  const maintenanceEntries = [...maintenanceCatalog]
    .sort((left, right) => left.name.localeCompare(right.name))
    .map(operation => {
      const name = uniqueName(
        operation.clientName ?? `${TOOL_PREFIX}maintenance_${sanitizeName(operation.name)}`,
        usedNames,
      );
      replacements.set(operation.name, name);
      return { operation, name };
    });

  const rewriteDescription = createDescriptionRewriter(replacements);
  const tools: ToolDefinition[] = [];
  const writeOperations = new Map<string, string>();

  for (const { remote, name } of queryEntries) {
    tools.push(createRemoteTool(service, name, rewriteDescription(remote.description), remote));
  }

  for (const { operation, name } of maintenanceEntries) {
    const descriptionParts = [operation.description];
    if (operation.constraints?.length) {
      descriptionParts.push(`约束：${operation.constraints.join('；')}`);
    }
    descriptionParts.push(operation.readOnly ? '只读操作。' : '写操作：执行前需要用户审批。');
    tools.push({
      name,
      description: rewriteDescription(descriptionParts.filter(Boolean).join('\n\n')),
      parameters: operation.parameters,
      host: 'independent',
      output: RAW_TOOL_RESULT_OUTPUT,
      async execute(args, exec) {
        return toAnyResultValue(
          await service.callMaintenanceOperation(operation.name, ensureObjectInput(args), exec),
        );
      },
    });
    if (!operation.readOnly) {
      writeOperations.set(name, operation.name);
    }
  }

  return { tools, writeOperations, rewriteText: rewriteDescription };
}

function createRemoteTool(
  service: DataAgentService,
  name: string,
  description: string,
  remote: QueryCatalogItem,
): ToolDefinition {
  return {
    name,
    description,
    parameters: remote.parameters,
    host: 'independent',
    output: RAW_TOOL_RESULT_OUTPUT,
    async execute(args, exec) {
      return toResultValue(await service.callTool(remote.name, ensureObjectInput(args), exec));
    },
  };
}

function ensureObjectInput(args: unknown): Record<string, unknown> {
  if (!isPlainJsonRecord(args)) {
    throw new ToolArgsError(['arguments must be a JSON object']);
  }
  return args;
}

function sanitizeName(name: string): string {
  const sanitized = name.replace(/[^A-Za-z0-9_-]/g, '_').replace(/^_+|_+$/g, '');
  return sanitized || 'tool';
}

function uniqueName(base: string, usedNames: Set<string>): string {
  if (!usedNames.has(base)) {
    usedNames.add(base);
    return base;
  }
  let index = 2;
  while (usedNames.has(`${base}_${index}`)) {
    index += 1;
  }
  const name = `${base}_${index}`;
  usedNames.add(name);
  return name;
}

function createDescriptionRewriter(
  replacements: ReadonlyMap<string, string>,
): (description: string) => string {
  const patterns = [...replacements.entries()]
    .filter(([from, to]) => from !== to)
    .sort(([left], [right]) => right.length - left.length)
    .map(([from, to]) => ({
      pattern: new RegExp(`(?<![A-Za-z0-9_])${escapeRegExp(from)}(?![A-Za-z0-9_])`, 'g'),
      replacement: to,
    }));
  return description =>
    patterns.reduce(
      (current, { pattern, replacement }) => current.replace(pattern, replacement),
      description,
    );
}

function escapeRegExp(value: string): string {
  return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}
