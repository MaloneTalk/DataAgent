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

import type { ToolOutputDefinition } from '@deepseek-ai/dsh-tools';
import type { JsonValue } from '@deepseek-ai/dsh-util-values';
import type { ToolResultVo } from '@malone-talk/data-agent-cli';
import { DataAgentError } from './errors.js';

export const TOOL_PREFIX = 'dataagent_';
export const CONFIRM_METRIC_TOOL = `${TOOL_PREFIX}confirm_metric_choice`;
export const EXPORT_RESULT_TOOL = `${TOOL_PREFIX}export_result`;

export interface ToolResultValue {
  readonly text: string;
  readonly metadata: JsonValue;
  readonly traceId: string | null;
}

export const TOOL_RESULT_OUTPUT = {
  schema: {
    type: 'object',
    additionalProperties: false,
    properties: {
      text: { type: 'string' },
      metadata: { type: 'json' },
      traceId: { oneOf: [{ type: 'string' }, { type: 'null' }] },
    },
  },
  render: (_args: unknown, value: ToolResultValue) => [{ type: 'text' as const, text: value.text }],
} as const;

export const RAW_TOOL_RESULT_OUTPUT: ToolOutputDefinition = {
  schema: {
    type: 'object',
    additionalProperties: false,
    required: ['text', 'metadata', 'traceId'],
    properties: {
      text: { type: 'string' },
      metadata: {},
      traceId: { oneOf: [{ type: 'string' }, { type: 'null' }] },
    },
  },
  render(_args, value) {
    if (isRecord(value) && typeof value.text === 'string') {
      return [{ type: 'text', text: value.text }];
    }
    return [{ type: 'text', text: JSON.stringify(value) }];
  },
};

export function toResultValue(result: ToolResultVo): ToolResultValue {
  const metadata = toJsonValue(result.metadata);
  if (metadata === undefined) {
    throw new DataAgentError(
      'DataAgent returned invalid tool metadata.',
      'DATAAGENT_INVALID_RESPONSE',
    );
  }
  return { text: result.text, metadata, traceId: result.traceId ?? null };
}

export function toAnyResultValue(value: unknown): ToolResultValue {
  const metadata = toJsonValue(value);
  if (metadata === undefined) {
    throw new DataAgentError(
      'DataAgent returned invalid response data.',
      'DATAAGENT_INVALID_RESPONSE',
    );
  }
  return { text: JSON.stringify(metadata), metadata, traceId: null };
}

export function toJsonValue(value: unknown): JsonValue | undefined {
  if (value === null || typeof value === 'string' || typeof value === 'boolean') {
    return value;
  }
  if (typeof value === 'number') {
    return Number.isFinite(value) ? value : undefined;
  }
  if (Array.isArray(value)) {
    const items: JsonValue[] = [];
    for (const item of value) {
      const converted = toJsonValue(item);
      if (converted === undefined) {
        return undefined;
      }
      items.push(converted);
    }
    return items;
  }
  if (typeof value === 'object') {
    const record: Record<string, JsonValue> = {};
    for (const [key, item] of Object.entries(value)) {
      const converted = toJsonValue(item);
      if (converted === undefined) {
        return undefined;
      }
      record[key] = converted;
    }
    return record;
  }
  return undefined;
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}
