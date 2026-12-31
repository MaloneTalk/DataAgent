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

import { ToolArgsError, isPlainJsonRecord } from '@deepseek-ai/dsh-tools';
import type { ToolDefinition } from '@deepseek-ai/dsh-tools';
import type { AgentToolVo, CliOperationVo } from '@malone-talk/data-agent-cli';
import { DataAgentService } from './service.js';
import {
  EXPORT_RESULT_TOOL,
  RAW_TOOL_RESULT_OUTPUT,
  toAnyResultValue,
  toResultValue,
} from './tool-output.js';

export interface DynamicToolSet {
  readonly tools: ToolDefinition[];
  readonly writeOperations: ReadonlyMap<string, string>;
  readonly maintenanceOperations: readonly { readonly name: string; readonly readOnly: boolean }[];
}

export function createDynamicTools(
  service: DataAgentService,
  queryCatalog: readonly AgentToolVo[],
  maintenanceCatalog: readonly CliOperationVo[],
): DynamicToolSet {
  const usedNames = new Set<string>([EXPORT_RESULT_TOOL]);

  const queryEntries = [...queryCatalog]
    .sort((left, right) => left.name.localeCompare(right.name))
    .map(remote => ({
      remote,
      name: uniqueName(remote.clientName ?? remote.name, usedNames),
    }));

  const maintenanceEntries = [...maintenanceCatalog]
    .sort((left, right) => left.name.localeCompare(right.name))
    .map(operation => ({
      operation,
      name: uniqueName(operation.clientName ?? operation.name, usedNames),
    }));

  const tools: ToolDefinition[] = [];
  const writeOperations = new Map<string, string>();
  const maintenanceOperations: { name: string; readOnly: boolean }[] = [];

  for (const { remote, name } of queryEntries) {
    tools.push(createRemoteTool(service, name, remote));
  }

  for (const { operation, name } of maintenanceEntries) {
    const descriptionParts = [operation.description];
    if (operation.constraints?.length) {
      descriptionParts.push(`约束：${operation.constraints.join('；')}`);
    }
    descriptionParts.push(operation.readOnly ? '只读操作。' : '写操作：执行前需要用户审批。');
    tools.push({
      name,
      description: descriptionParts.filter(Boolean).join('\n\n'),
      parameters: operation.parameters,
      host: 'independent',
      output: RAW_TOOL_RESULT_OUTPUT,
      async execute(args, exec) {
        return toAnyResultValue(
          await service.callMaintenanceOperation(operation.name, ensureObjectInput(args), exec),
        );
      },
    });
    maintenanceOperations.push({ name, readOnly: operation.readOnly });
    if (!operation.readOnly) {
      writeOperations.set(name, operation.name);
    }
  }

  return { tools, writeOperations, maintenanceOperations };
}

function createRemoteTool(
  service: DataAgentService,
  name: string,
  remote: AgentToolVo,
): ToolDefinition {
  return {
    name,
    description: remote.description,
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
