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

export type SecondFactorMethod = 'TOTP' | 'PASSKEY' | 'RECOVERY_CODE';

export interface StepUpToken {
  token: string;
  expiresAt: string;
}

export interface SecondFactorChallenge {
  errorCode: 'SECOND_FACTOR_REQUIRED' | 'SECOND_FACTOR_SETUP_REQUIRED';
  requiredMethods?: SecondFactorMethod[];
  message?: string;
  hint?: string;
  toolName?: string;
}

export interface SecondFactorContext {
  signal?: AbortSignal;
  client: DataAgentClient;
}

export interface SecondFactorHandler {
  getStepUpToken(): StepUpToken | undefined;
  acquire(
    challenge: SecondFactorChallenge,
    context: SecondFactorContext,
  ): Promise<StepUpToken | null>;
}

export interface SecondFactorStatusVo {
  enabled: boolean;
  roleForced: boolean;
  userEnabled: boolean;
  effectiveRequired: boolean;
  setupRequired: boolean;
  totpEnabled: boolean;
  passkeyEnabled: boolean;
  passkeys: Array<{
    id: number;
    name: string;
    createTime: string | null;
    lastUsedAt: string | null;
  }>;
  recoveryCodeCount: number;
}

export interface SecondFactorVerificationVo {
  verificationId: string;
  verificationUrl: string;
  userCode: string;
  pollSecret: string;
  expiresAt: string;
}

export interface SecondFactorVerificationStatusVo {
  status: string;
  stepUp?: StepUpToken | null;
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
  secondFactorHandler?: SecondFactorHandler;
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
  private readonly secondFactorHandler?: SecondFactorHandler;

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
    this.secondFactorHandler = options.secondFactorHandler;
  }

  /** 将服务端返回的相对验证地址解析为完整 URL，供浏览器打开。 */
  resolveUrl(url: string): string {
    if (/^https?:\/\//i.test(url)) return url;
    return `${this.baseUrl.replace(/\/+$/, '')}${url.startsWith('/') ? '' : '/'}${url}`;
  }

  getSecondFactorStatus(signal?: AbortSignal): Promise<SecondFactorStatusVo> {
    return this.request<SecondFactorStatusVo>('GET', '/agent/2fa/status', undefined, signal, false);
  }

  verifyTotp(code: string, signal?: AbortSignal): Promise<StepUpToken> {
    return this.request<StepUpToken>('POST', '/agent/2fa/totp/verify', { code }, signal, false);
  }

  verifyRecoveryCode(code: string, signal?: AbortSignal): Promise<StepUpToken> {
    return this.request<StepUpToken>(
      'POST',
      '/agent/2fa/recovery-codes/verify',
      { code },
      signal,
      false,
    );
  }

  createSecondFactorVerificationSession(
    input?: { toolName?: string },
    signal?: AbortSignal,
  ): Promise<SecondFactorVerificationVo> {
    return this.request<SecondFactorVerificationVo>(
      'POST',
      '/agent/2fa/verification-sessions',
      input ?? {},
      signal,
      false,
    );
  }

  pollSecondFactorVerificationSession(
    verificationId: string,
    pollSecret: string,
    signal?: AbortSignal,
  ): Promise<SecondFactorVerificationStatusVo> {
    return this.request<SecondFactorVerificationStatusVo>(
      'GET',
      `/agent/2fa/verification-sessions/${encodeURIComponent(verificationId)}?pollSecret=${encodeURIComponent(pollSecret)}`,
      undefined,
      signal,
      false,
    );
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
    let retried = false;
    while (true) {
      const result = await this.request<ToolResultVo>(
        'POST',
        `/agent/tools/${encodeURIComponent(name)}`,
        input,
        signal,
      );
      const toolResult = { ...result, metadata: result.metadata ?? {} };
      const errorCode = toolResult.metadata.errorCode;
      if (
        !retried &&
        this.secondFactorHandler &&
        isSecondFactorErrorCode(errorCode) &&
        (await this.acquireSecondFactor(
          {
            errorCode,
            message: stringValue(toolResult.metadata.message) ?? result.text,
            hint: stringValue(toolResult.metadata.hint),
            toolName: name,
          },
          signal,
        ))
      ) {
        retried = true;
        continue;
      }
      return toolResult;
    }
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
    retried = false,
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
      if (
        error instanceof CliError &&
        !retried &&
        this.secondFactorHandler &&
        isSecondFactorErrorCode(error.errorCode) &&
        (await this.acquireSecondFactor(
          {
            errorCode: error.errorCode as SecondFactorChallenge['errorCode'],
            message: error.message,
            hint: error.hint,
          },
          signal,
        ))
      ) {
        return this.exportResult(resultId, onResponse, signal, true);
      }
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
    const stepUp = this.secondFactorHandler?.getStepUpToken();
    if (stepUp && new Date(stepUp.expiresAt).getTime() > Date.now()) {
      headers['X-Step-Up-Token'] = stepUp.token;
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
    allowSecondFactor = true,
    retried = false,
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
      if (
        error instanceof CliError &&
        allowSecondFactor &&
        !retried &&
        this.secondFactorHandler &&
        isSecondFactorErrorCode(error.errorCode) &&
        (await this.acquireSecondFactor(
          {
            errorCode: error.errorCode as SecondFactorChallenge['errorCode'],
            message: error.message,
            hint: error.hint,
          },
          signal,
        ))
      ) {
        return this.request<T>(method, path, body, signal, allowSecondFactor, true);
      }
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

  private async acquireSecondFactor(
    challenge: SecondFactorChallenge,
    signal?: AbortSignal,
  ): Promise<boolean> {
    const handler = this.secondFactorHandler;
    if (!handler) return false;
    const token = await handler.acquire(challenge, { signal, client: this });
    return Boolean(token);
  }

  private log(message: string): void {
    if (this.verbose && this.logger) {
      this.logger(message);
    }
  }
}

function isSecondFactorErrorCode(
  value: unknown,
): value is 'SECOND_FACTOR_REQUIRED' | 'SECOND_FACTOR_SETUP_REQUIRED' {
  return value === 'SECOND_FACTOR_REQUIRED' || value === 'SECOND_FACTOR_SETUP_REQUIRED';
}

function stringValue(value: unknown): string | undefined {
  return typeof value === 'string' && value.length > 0 ? value : undefined;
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
