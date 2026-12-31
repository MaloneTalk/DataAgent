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
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

import { DEFAULT_SESSION_KEY } from '../trace/store.js';
import { CliError, ExitCode } from '../errors.js';

export interface UserPatVo {
  id: number;
  name: string;
  tokenPrefix: string;
  scope?: number;
  expiresAt: string;
  lastUsedAt?: string | null;
  revokedAt?: string | null;
  createTime: string;
}

export interface AgentToolVo {
  name: string;
  clientName?: string;
  description: string;
  parameters: Record<string, unknown>;
}

export interface CliOperationVo {
  name: string;
  clientName?: string;
  description: string;
  readOnly: boolean;
  constraints?: string[];
  parameters: Record<string, unknown>;
}

export interface ToolResultVo {
  text: string;
  metadata: Record<string, unknown>;
  traceId?: string | null;
}

export interface CliSkillVo {
  content: string;
}

export interface CliMetaVo {
  minVersion: string;
  features?: string[];
}

export interface TraceProvider {
  (sessionKey: string): Promise<{ traceparent: string; traceId: string }>;
}

export interface DataAgentClientOptions {
  baseUrl: string;
  token?: string;
  timeoutMs: number;
  version: string;
  sessionId?: string;
  userAgent?: string;
  verbose?: boolean;
  logger?: (message: string) => void;
  traceProvider: TraceProvider;
}

interface ApiEnvelope<T> {
  code: number;
  errorCode?: string | null;
  message?: string;
  hint?: string | null;
  data?: T;
}

export class DataAgentClient {
  private readonly baseUrl: string;
  private readonly token?: string;
  private readonly timeoutMs: number;
  private readonly version: string;
  private readonly sessionId?: string;
  private readonly userAgent: string;
  private readonly verbose: boolean;
  private readonly logger?: (message: string) => void;
  private readonly traceProvider: TraceProvider;

  constructor(options: DataAgentClientOptions) {
    this.baseUrl = options.baseUrl;
    this.token = options.token;
    this.timeoutMs = options.timeoutMs;
    this.version = options.version;
    this.sessionId = options.sessionId;
    this.userAgent = options.userAgent ?? `data-agent-cli/${options.version}`;
    this.verbose = Boolean(options.verbose);
    this.logger = options.logger;
    this.traceProvider = options.traceProvider;
  }

  health(signal?: AbortSignal): Promise<UserPatVo> {
    return this.request<UserPatVo>('GET', '/agent/health', undefined, signal);
  }

  skill(signal?: AbortSignal): Promise<CliSkillVo> {
    return this.request<CliSkillVo>('GET', '/agent/public/skill', undefined, signal);
  }

  meta(signal?: AbortSignal): Promise<CliMetaVo> {
    return this.request<CliMetaVo>('GET', '/agent/public/meta', undefined, signal);
  }

  listTools(signal?: AbortSignal): Promise<AgentToolVo[]> {
    return this.request<AgentToolVo[]>('GET', '/agent/tools', undefined, signal);
  }

  async callTool(
    name: string,
    input: Record<string, unknown>,
    signal?: AbortSignal,
  ): Promise<ToolResultVo> {
    const result = await this.request<ToolResultVo>(
      'POST',
      `/agent/tools/${encodeURIComponent(name)}`,
      input,
      signal,
    );
    return { ...result, metadata: result.metadata ?? {} };
  }

  listMaintenanceOperations(signal?: AbortSignal): Promise<CliOperationVo[]> {
    return this.request<CliOperationVo[]>(
      'GET',
      '/agent/maintenance/operations',
      undefined,
      signal,
    );
  }

  describeMaintenanceOperation(name: string, signal?: AbortSignal): Promise<CliOperationVo> {
    return this.request<CliOperationVo>(
      'GET',
      `/agent/maintenance/operations/${encodeURIComponent(name)}`,
      undefined,
      signal,
    );
  }

  callMaintenanceOperation(
    name: string,
    input: Record<string, unknown>,
    signal?: AbortSignal,
  ): Promise<unknown> {
    return this.request<unknown>(
      'POST',
      `/agent/maintenance/operations/${encodeURIComponent(name)}`,
      input,
      signal,
    );
  }

  async confirmMetricChoice(
    metricKey: string,
    choiceId: string,
    signal?: AbortSignal,
  ): Promise<{ value: boolean }> {
    if (typeof choiceId !== 'string' || !choiceId.trim()) {
      throw new CliError(
        ExitCode.Usage,
        'INVALID_CHOICE_ID',
        'Pass the current choiceId as the second argument to confirmMetricChoice.',
      );
    }
    const { metadata, text } = await this.callTool(
      'confirm_metric_choice',
      { choice_id: choiceId, metric_key: metricKey },
      signal,
    );
    // A rejected tool call and a stale choice require different recovery steps.
    const { errorCode, message, hint, confirmed } = metadata;
    if (typeof errorCode === 'string' && errorCode) {
      throw new CliError(
        ExitCode.Server,
        errorCode,
        typeof message === 'string' ? message : text,
        typeof hint === 'string' ? hint : undefined,
      );
    }
    if (typeof confirmed !== 'boolean') {
      throw new CliError(
        ExitCode.Server,
        'INVALID_RESPONSE',
        'Missing metric confirmation status.',
      );
    }
    return { value: confirmed };
  }

  async exportResult(
    resultId: string,
    onResponse: (response: Response) => Promise<void>,
    signal?: AbortSignal,
  ): Promise<void> {
    const path = `/agent/results/${encodeURIComponent(resultId)}/export`;
    const headers = await this.buildHeaders('text/csv, application/json', false);
    const controller = new AbortController();
    const forwardAbort = () => controller.abort();
    if (signal) {
      if (signal.aborted) {
        controller.abort();
      } else {
        signal.addEventListener('abort', forwardAbort, { once: true });
      }
    }
    const timer = setTimeout(() => controller.abort(), this.timeoutMs);
    this.log(`GET ${path}`);
    try {
      const response = await fetch(`${this.baseUrl}${path}`, {
        method: 'GET',
        headers,
        signal: controller.signal,
      });
      this.log(`GET ${path} -> ${response.status}`);
      if (!response.ok) {
        const text = await response.text();
        let envelope: ApiEnvelope<unknown> | undefined;
        try {
          envelope = parseEnvelope<unknown>(text);
        } catch {
          envelope = undefined;
        }
        if (response.status === 404) {
          const supported = await this.supportsFeature('resultExport', signal);
          if (supported === false) {
            throw new CliError(
              ExitCode.Server,
              'SERVER_VERSION_UNSUPPORTED',
              'The DataAgent server does not support result export. Please upgrade the DataAgent server.',
            );
          }
        }
        throw httpError(response.status, envelope);
      }
      const contentType = response.headers.get('content-type') ?? '';
      if (!contentType.toLowerCase().startsWith('text/csv')) {
        const text = await response.text();
        const envelope = parseEnvelope<unknown>(text);
        if (envelope === undefined) {
          throw new CliError(
            ExitCode.Server,
            'INVALID_RESPONSE',
            'Server returned empty response.',
          );
        }
        if (envelope.code !== 200 || envelope.errorCode) {
          throw envelopeError(envelope);
        }
        throw new CliError(
          ExitCode.Server,
          'INVALID_RESPONSE',
          `Unexpected export response content type: ${contentType || 'unknown'}`,
        );
      }
      await onResponse(response);
    } catch (error) {
      if (error instanceof CliError) {
        throw error;
      }
      if (isAbortError(error)) {
        if (signal?.aborted) {
          throw new CliError(ExitCode.Network, 'ABORTED', 'Export was cancelled.');
        }
        throw new CliError(
          ExitCode.Network,
          'TIMEOUT',
          `Request timed out after ${this.timeoutMs} ms.`,
        );
      }
      const message = error instanceof Error ? error.message : String(error);
      throw new CliError(ExitCode.Network, 'NETWORK_ERROR', `Request failed: ${message}`);
    } finally {
      clearTimeout(timer);
      signal?.removeEventListener('abort', forwardAbort);
    }
  }

  private async supportsFeature(
    feature: string,
    signal?: AbortSignal,
  ): Promise<boolean | undefined> {
    try {
      const meta = await this.meta(signal);
      return Array.isArray(meta.features) ? meta.features.includes(feature) : false;
    } catch (error) {
      if (
        error instanceof CliError &&
        (error.errorCode === 'HTTP_404' || error.errorCode === 'RESOURCE_NOT_FOUND')
      ) {
        return false;
      }
      return undefined;
    }
  }

  private async buildHeaders(accept: string, hasBody: boolean): Promise<Record<string, string>> {
    const sessionKey = this.sessionId ?? DEFAULT_SESSION_KEY;
    const trace = await this.traceProvider(sessionKey);
    const headers: Record<string, string> = {
      Accept: accept,
      'User-Agent': this.userAgent,
      traceparent: trace.traceparent,
    };
    if (this.token) {
      headers.Authorization = `Bearer ${this.token}`;
    }
    if (this.sessionId) {
      headers['X-Session-Id'] = this.sessionId;
    }
    if (hasBody) {
      headers['Content-Type'] = 'application/json';
    }
    return headers;
  }

  private async request<T>(
    method: string,
    path: string,
    body?: unknown,
    signal?: AbortSignal,
  ): Promise<T> {
    const headers = await this.buildHeaders('application/json', body !== undefined);
    const controller = new AbortController();
    const forwardAbort = () => controller.abort();
    if (signal) {
      if (signal.aborted) {
        controller.abort();
      } else {
        signal.addEventListener('abort', forwardAbort, { once: true });
      }
    }
    const timer = setTimeout(() => controller.abort(), this.timeoutMs);
    this.log(`${method} ${path}`);
    try {
      const response = await fetch(`${this.baseUrl}${path}`, {
        method,
        headers,
        body: body === undefined ? undefined : JSON.stringify(body),
        signal: controller.signal,
      });
      this.log(`${method} ${path} -> ${response.status}`);
      const text = await response.text();
      const envelope = parseEnvelope<T>(text);
      if (!response.ok) {
        throw httpError(response.status, envelope);
      }
      if (envelope === undefined) {
        throw new CliError(ExitCode.Server, 'INVALID_RESPONSE', 'Server returned empty response.');
      }
      if (envelope.code !== 200 || envelope.errorCode) {
        throw envelopeError(envelope);
      }
      return envelope.data as T;
    } catch (error) {
      if (error instanceof CliError) {
        throw error;
      }
      if (isAbortError(error)) {
        if (signal?.aborted) {
          throw new CliError(ExitCode.Network, 'ABORTED', 'Request was cancelled.');
        }
        throw new CliError(
          ExitCode.Network,
          'TIMEOUT',
          `Request timed out after ${this.timeoutMs} ms.`,
        );
      }
      const message = error instanceof Error ? error.message : String(error);
      throw new CliError(ExitCode.Network, 'NETWORK_ERROR', `Request failed: ${message}`);
    } finally {
      clearTimeout(timer);
      signal?.removeEventListener('abort', forwardAbort);
    }
  }

  private log(message: string): void {
    if (this.verbose && this.logger) {
      this.logger(message);
    }
  }
}

function parseEnvelope<T>(text: string): ApiEnvelope<T> | undefined {
  if (!text.trim()) {
    return undefined;
  }
  let parsed: unknown;
  try {
    parsed = JSON.parse(text);
  } catch {
    throw new CliError(ExitCode.Server, 'INVALID_RESPONSE', 'Server returned invalid JSON.');
  }
  if (typeof parsed !== 'object' || parsed === null || Array.isArray(parsed)) {
    throw new CliError(ExitCode.Server, 'INVALID_RESPONSE', 'Server returned unexpected JSON.');
  }
  return parsed as ApiEnvelope<T>;
}

function httpError<T>(status: number, envelope: ApiEnvelope<T> | undefined): CliError {
  const errorCode = envelope?.errorCode || `HTTP_${status}`;
  const message = withCliUpgradeHint(
    errorCode,
    envelope?.message || `Request failed with HTTP ${status}.`,
  );
  return new CliError(statusExitCode(status), errorCode, message, envelope?.hint ?? undefined);
}

function envelopeError<T>(envelope: ApiEnvelope<T>): CliError {
  const status = typeof envelope.code === 'number' ? envelope.code : 500;
  const errorCode = envelope.errorCode || 'REQUEST_FAILED';
  return new CliError(
    statusExitCode(status),
    errorCode,
    withCliUpgradeHint(errorCode, envelope.message || 'Request failed.'),
    envelope.hint ?? undefined,
  );
}

function withCliUpgradeHint(errorCode: string, message: string): string {
  if (errorCode !== 'CLIENT_VERSION_UNSUPPORTED') {
    return message;
  }
  return (
    `${message} Upgrade required: run ` + '`npm install -g @malone-talk/data-agent-cli@latest`.'
  );
}

function statusExitCode(status: number): ExitCode {
  if (status === 401 || status === 403) {
    return ExitCode.Auth;
  }
  if (status === 400 || status === 409 || status === 422) {
    return ExitCode.Usage;
  }
  return ExitCode.Server;
}

function isAbortError(error: unknown): boolean {
  return error instanceof Error && error.name === 'AbortError';
}
