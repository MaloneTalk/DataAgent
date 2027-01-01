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

import axios from 'axios';
import type { AxiosInstance, AxiosResponse, InternalAxiosRequestConfig } from 'axios';
import { translate } from '@/i18n';
import { translateErrorCode } from '@/i18n/errorMessages';

interface ApiResponse<T = unknown> {
  code: number;
  errorCode?: string;
  data: T;
  message: string;
  hint?: string;
}

export interface FieldValidationError {
  field: string;
  message: string;
}

export type FieldErrorMap = Record<string, string>;

export class ApiError extends Error {
  code?: number;
  errorCode?: string;
  hint?: string;
  details?: unknown;

  constructor(
    message: string,
    options: { code?: number; errorCode?: string; hint?: string; details?: unknown } = {},
  ) {
    super(message);
    this.name = 'ApiError';
    this.code = options.code;
    this.errorCode = options.errorCode;
    this.hint = options.hint;
    this.details = options.details;
    Object.setPrototypeOf(this, ApiError.prototype);
  }
}

interface AuthHooks {
  getToken: () => string | null;
  getStepUpToken: () => string | null;
  requireStepUp: (error: ApiError) => Promise<boolean>;
  onSecondFactorSetupRequired: () => void;
  onUnauthorized: (message: string) => void;
  onForbidden: () => void;
  showError: (error: ApiError) => void;
}

let authHooks: AuthHooks = {
  getToken: () => null,
  getStepUpToken: () => null,
  requireStepUp: async () => false,
  onSecondFactorSetupRequired: () => {},
  onUnauthorized: () => {},
  onForbidden: () => {},
  showError: () => {},
};

export function configureAuthHooks(hooks: AuthHooks) {
  authHooks = hooks;
}

export function getAuthToken() {
  return authHooks.getToken();
}

export function getStepUpToken() {
  return authHooks.getStepUpToken();
}

const service: AxiosInstance = axios.create({
  baseURL: '/api',
  timeout: 30000,
});

service.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  const token = getAuthToken();
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  const stepUpToken = getStepUpToken();
  if (stepUpToken) {
    config.headers['X-Step-Up-Token'] = stepUpToken;
  }
  return config;
});

/** SSE/原生 fetch 链路复用：401 时清凭证并跳登录。 */
export function handleUnauthorized(message: string) {
  authHooks.onUnauthorized(message);
}

function isCredentialEndpoint(url?: string) {
  return (
    url === '/auth/login' ||
    url?.endsWith('/auth/login') === true ||
    url?.endsWith('/auth/oauth/exchange') === true ||
    url?.endsWith('/auth/2fa/totp/verify') === true ||
    url?.endsWith('/auth/2fa/recovery-codes/verify') === true ||
    url?.endsWith('/auth/2fa/passkey/verify') === true
  );
}

function isSecondFactorEndpoint(url?: string) {
  return url?.includes('/auth/2fa/') === true;
}

function isSecondFactorErrorCode(errorCode?: string | null) {
  return errorCode === 'SECOND_FACTOR_REQUIRED' || errorCode === 'SECOND_FACTOR_SETUP_REQUIRED';
}

interface StepUpRetryConfig extends InternalAxiosRequestConfig {
  __stepUpRetried?: boolean;
}

service.interceptors.response.use(
  (response: AxiosResponse<ApiResponse>) => {
    if (response.config.responseType === 'blob') {
      return response;
    }
    const res = response.data;
    if (res.code !== 200) {
      return Promise.reject(
        handleApiError(res, translate('errors.requestFailed'), undefined, {
          credentialRequest: isCredentialEndpoint(response.config.url),
        }),
      );
    }
    return response;
  },
  async error => {
    let body = error.response?.data;
    if (body instanceof Blob) {
      try {
        body = JSON.parse(await body.text());
      } catch {
        body = undefined;
      }
    }
    const config = error.config as StepUpRetryConfig | undefined;
    const apiError = handleApiError(
      body,
      error.message || translate('errors.networkError'),
      error.response?.status,
      { credentialRequest: isCredentialEndpoint(config?.url) },
    );
    if (
      apiError.errorCode === 'SECOND_FACTOR_REQUIRED' &&
      config &&
      !config.__stepUpRetried &&
      !isSecondFactorEndpoint(config.url)
    ) {
      const verified = await authHooks.requireStepUp(apiError);
      if (verified) {
        config.__stepUpRetried = true;
        return service.request(config);
      }
    }
    return Promise.reject(apiError);
  },
);

interface ApiErrorOptions {
  /** 登录凭据校验失败不是会话过期，由登录页自行展示次数与锁定倒计时。 */
  credentialRequest?: boolean;
}

/** Axios 和 SSE 共用错误转换、权限变更通知及登录失效处理。 */
export function handleApiError(
  response: Partial<ApiResponse> | undefined,
  fallbackMessage: string,
  status?: number,
  options: ApiErrorOptions = {},
): ApiError {
  const responseStatus = status ?? response?.code;
  const credentialFailure = responseStatus === 401 && options.credentialRequest === true;
  const message =
    responseStatus === 401 && !credentialFailure
      ? translate('errors.sessionExpired')
      : fallbackMessage;
  const secondFactorError = isSecondFactorErrorCode(response?.errorCode);
  const resolvedMessage = resolveMessage(response, message);
  const translatedMessage = isFieldValidationErrors(response?.data)
    ? null
    : translateErrorCode(response?.errorCode);
  const error = new ApiError(translatedMessage ?? resolvedMessage, {
    code: response?.code ?? status,
    errorCode: response?.errorCode,
    hint: response?.hint,
    details: response?.data,
  });
  if (secondFactorError) {
    if (response?.errorCode === 'SECOND_FACTOR_SETUP_REQUIRED') {
      authHooks.onSecondFactorSetupRequired();
    }
  } else if (responseStatus === 401 && !credentialFailure) {
    handleUnauthorized(error.message);
  } else if (!options.credentialRequest) {
    if (responseStatus === 403) authHooks.onForbidden();
    showApiError(error);
  }
  return error;
}

function resolveMessage(
  response: Partial<ApiResponse> | undefined,
  fallbackMessage: string,
): string {
  if (isFieldValidationErrors(response?.data)) {
    return response.data.map(error => `${error.field}: ${error.message}`).join('\n');
  }
  return response?.message || fallbackMessage;
}

function showApiError(error: ApiError) {
  if (!isFieldValidationErrors(error.details)) {
    authHooks.showError(error);
  }
}

export function getFieldErrorMap(error: unknown): FieldErrorMap {
  if (!(error instanceof ApiError) || !isFieldValidationErrors(error.details)) {
    return {};
  }
  return error.details.reduce<FieldErrorMap>((result, item) => {
    result[item.field] = item.message;
    return result;
  }, {});
}

export function isFieldValidationErrors(value: unknown): value is FieldValidationError[] {
  return (
    Array.isArray(value) &&
    value.length > 0 &&
    value.every(
      item =>
        item !== null &&
        typeof item === 'object' &&
        typeof (item as FieldValidationError).field === 'string' &&
        typeof (item as FieldValidationError).message === 'string',
    )
  );
}

export default service;
export type { ApiResponse };
