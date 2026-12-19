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

import { randomBytes } from 'node:crypto';
import { CliError, DataAgentClient, VERSION } from '@malone-talk/data-agent-cli';
import type {
  AgentToolVo,
  CliOperationVo,
  DataAgentClientOptions,
  ToolResultVo,
} from '@malone-talk/data-agent-cli';
import { ToolContextUnavailableError } from '@deepseek-ai/dsh-tools';
import type { ToolRunContext } from '@deepseek-ai/dsh-tools';
import type { ResolvedConfig } from './config.js';
import { DataAgentError } from './errors.js';
import { PLUGIN_VERSION } from './version.js';

const TRACE_IDLE_MS = 30 * 60 * 1000;
const MAX_TRACE_ENTRIES = 1024;

interface ClientOptionsWithUserAgent extends DataAgentClientOptions {
  readonly userAgent: string;
}

interface TraceEntry {
  readonly traceId: string;
  readonly lastUsedAt: number;
}

export class DataAgentService {
  private readonly traces = new Map<string, TraceEntry>();

  constructor(private readonly config: ResolvedConfig) {}

  async listTools(signal?: AbortSignal): Promise<AgentToolVo[]> {
    try {
      return await this.initClient().listTools(signal);
    } catch (error) {
      throw mapClientError(error, signal);
    }
  }

  async skill(signal?: AbortSignal): Promise<string> {
    try {
      return (await this.initClient().skill(signal)).content;
    } catch (error) {
      throw mapClientError(error, signal);
    }
  }

  async listMaintenanceOperations(signal?: AbortSignal): Promise<CliOperationVo[]> {
    try {
      return await this.initClient().listMaintenanceOperations(signal);
    } catch (error) {
      throw mapClientError(error, signal);
    }
  }

  async callTool(
    serverTool: string,
    input: Record<string, unknown>,
    exec: ToolRunContext,
  ): Promise<ToolResultVo> {
    try {
      const client = this.createClient(exec);
      const result = await client.callTool(serverTool, compactInput(input), exec.signal);
      const metadata = result.metadata ?? {};
      const errorCode = nonEmptyString(metadata.errorCode);
      if (metadata.success === false || errorCode) {
        const message = nonEmptyString(metadata.message) ?? result.text;
        const hint = nonEmptyString(metadata.hint);
        throw new DataAgentError(withHint(message, hint), errorCode ?? 'DATAAGENT_TOOL_FAILED');
      }
      return result;
    } catch (error) {
      throw mapClientError(error, exec.signal);
    }
  }

  async callMaintenanceOperation(
    operationName: string,
    input: Record<string, unknown>,
    exec: ToolRunContext,
  ): Promise<unknown> {
    try {
      return await this.createClient(exec).callMaintenanceOperation(
        operationName,
        input,
        exec.signal,
      );
    } catch (error) {
      throw mapClientError(error, exec.signal);
    }
  }

  async confirmMetricChoice(metricKey: string, exec: ToolRunContext): Promise<boolean> {
    try {
      const result = await this.createClient(exec).confirmMetricChoice(metricKey, exec.signal);
      return result.value;
    } catch (error) {
      throw mapClientError(error, exec.signal);
    }
  }

  async exportResult(
    resultId: string,
    onResponse: (response: Response) => Promise<void>,
    exec: ToolRunContext,
  ): Promise<void> {
    try {
      await this.createClient(exec).exportResult(resultId, onResponse, exec.signal);
    } catch (error) {
      throw mapClientError(error, exec.signal);
    }
  }

  private initClient(): DataAgentClient {
    return new DataAgentClient(this.baseClientOptions());
  }

  private createClient(exec: ToolRunContext): DataAgentClient {
    const agent = exec.agent;
    if (!agent) {
      throw new ToolContextUnavailableError('DataAgent tools require an active Agent session.');
    }
    return new DataAgentClient({
      ...this.baseClientOptions(),
      sessionId: `dsh-${String(agent.id)}`,
    });
  }

  private baseClientOptions(): ClientOptionsWithUserAgent {
    const token = this.config.token;
    if (!token) {
      throw new DataAgentError(
        'DataAgent personal access token is not configured. Set the plugin config token or DATAAGENT_TOKEN.',
        'DATAAGENT_AUTH_REQUIRED',
      );
    }
    return {
      baseUrl: this.config.baseUrl,
      token,
      timeoutMs: this.config.timeoutMs,
      version: VERSION,
      userAgent: `data-agent-dsh/${PLUGIN_VERSION}`,
      traceProvider: sessionKey => this.trace(sessionKey),
    };
  }

  private async trace(sessionKey: string): Promise<{ traceparent: string; traceId: string }> {
    const now = Date.now();
    const previous = this.traces.get(sessionKey);
    const traceId =
      previous && now - previous.lastUsedAt <= TRACE_IDLE_MS
        ? previous.traceId
        : randomBytes(16).toString('hex');
    this.traces.delete(sessionKey);
    this.traces.set(sessionKey, { traceId, lastUsedAt: now });
    if (this.traces.size > MAX_TRACE_ENTRIES) {
      const oldest = this.traces.keys().next();
      if (!oldest.done) {
        this.traces.delete(oldest.value);
      }
    }
    return {
      traceparent: `00-${traceId}-${randomBytes(8).toString('hex')}-01`,
      traceId,
    };
  }
}

function compactInput(input: Record<string, unknown>): Record<string, unknown> {
  return Object.fromEntries(Object.entries(input).filter(([, value]) => value !== undefined));
}

function nonEmptyString(value: unknown): string | undefined {
  return typeof value === 'string' && value.length > 0 ? value : undefined;
}

function withHint(message: string, hint: string | undefined): string {
  if (!hint || message.includes(hint)) {
    return message;
  }
  return `${message} ${hint}`;
}

function mapClientError(error: unknown, signal?: AbortSignal): unknown {
  if (signal?.aborted) {
    return abortError(signal);
  }
  if (error instanceof DataAgentError || error instanceof ToolContextUnavailableError) {
    return error;
  }
  if (error instanceof CliError) {
    return new DataAgentError(withHint(error.message, error.hint), error.errorCode, {
      cause: error,
    });
  }
  return error;
}

function abortError(signal: AbortSignal): Error {
  const reason: unknown = signal.reason;
  if (reason instanceof Error) {
    return reason;
  }
  const error = new Error('The operation was aborted.');
  error.name = 'AbortError';
  return error;
}
