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

import type { Volatile } from '@deepseek-ai/cordis';
import Schema from '@deepseek-ai/schemastery';
import { DataAgentError } from './errors.js';

export interface Config {
  baseUrl: Volatile<string>;
  token: Volatile<string | undefined>;
  timeoutMs: Volatile<number>;
}

export const Config = Schema.object({
  baseUrl: Schema.string()
    .default('http://localhost:8080')
    .description('DataAgent server base URL.')
    .volatile(),
  token: Schema.string()
    .role('secret')
    .description('DataAgent personal access token. Falls back to DATAAGENT_TOKEN.')
    .volatile(),
  timeoutMs: Schema.number()
    .min(1000)
    .default(60000)
    .description('DataAgent request timeout in milliseconds.')
    .volatile(),
});

export interface ResolvedConfig {
  readonly baseUrl: string;
  readonly token?: string;
  readonly timeoutMs: number;
}

export function resolveConfig(config: Config): ResolvedConfig {
  return {
    baseUrl: config.baseUrl.get().trim(),
    token: (config.token.get() ?? process.env.DATAAGENT_TOKEN)?.trim() || undefined,
    timeoutMs: config.timeoutMs.get(),
  };
}

export function normalizeBaseUrl(value: string): string {
  let url: URL;
  try {
    url = new URL(value.trim());
  } catch {
    throw new DataAgentError(`Invalid DataAgent baseUrl: ${value}`, 'DATAAGENT_INVALID_CONFIG');
  }
  if (url.protocol !== 'http:' && url.protocol !== 'https:') {
    throw new DataAgentError(
      'DataAgent baseUrl must use http or https.',
      'DATAAGENT_INVALID_CONFIG',
    );
  }
  return url.toString().replace(/\/+$/, '');
}
