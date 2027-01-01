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
 * limitations under the License.
 */

import request from './request';
import type { ApiResponse } from './request';
import type { BooleanVo } from './types';

export interface PasskeyCredential {
  id: number;
  name: string;
  createTime: string | null;
  lastUsedAt: string | null;
}

export interface SecondFactorStatus {
  enabled: boolean;
  roleForced: boolean;
  superAdminForced?: boolean;
  forcedBy?: 'SUPER_ADMIN' | 'ROLE' | 'USER' | 'NONE';
  roleName?: string | null;
  userEnabled: boolean;
  effectiveRequired: boolean;
  setupRequired: boolean;
  totpEnabled: boolean;
  passkeyEnabled: boolean;
  passkeys: PasskeyCredential[];
  recoveryCodeCount: number;
}

export interface StepUpToken {
  token: string;
  expiresAt: string;
}

export interface TotpSetup {
  secret: string;
  otpauthUri: string;
}

export interface PasskeyOptions {
  challengeToken: string;
  publicKey: Record<string, unknown>;
}

export interface PasskeyCredentialPayload {
  id: string;
  rawId: string;
  type: string;
  clientDataJSON?: string;
  attestationObject?: string;
  authenticatorData?: string;
  signature?: string;
  userHandle?: string;
  transports?: string[];
}

export function fetchSecondFactorStatus() {
  return request
    .get<ApiResponse<SecondFactorStatus>>('/auth/2fa/status')
    .then(res => res.data.data);
}

export function updateSecondFactorPreference(payload: { enabled: boolean; password?: string }) {
  return request
    .put<ApiResponse<SecondFactorStatus>>('/auth/2fa/preference', payload)
    .then(res => res.data.data);
}

export function setupTotp(password?: string) {
  return request
    .post<ApiResponse<TotpSetup>>('/auth/2fa/totp/setup', password ? { password } : {})
    .then(res => res.data.data);
}

export function fetchTotpEnrollment() {
  return request
    .post<ApiResponse<TotpSetup>>('/auth/2fa/totp/enrollment', {})
    .then(res => res.data.data);
}

export function confirmTotp(code: string) {
  return request
    .post<ApiResponse<{ codes: string[] }>>('/auth/2fa/totp/confirm', { code })
    .then(res => res.data.data.codes);
}

export function disableTotp(password?: string) {
  return request
    .post<ApiResponse<BooleanVo>>('/auth/2fa/totp/disable', password ? { password } : {})
    .then(res => res.data.data.value);
}

export function verifyTotp(code: string) {
  return request
    .post<ApiResponse<StepUpToken>>('/auth/2fa/totp/verify', { code })
    .then(res => res.data.data);
}

export function verifyRecoveryCode(code: string) {
  return request
    .post<ApiResponse<StepUpToken>>('/auth/2fa/recovery-codes/verify', { code })
    .then(res => res.data.data);
}

export function regenerateRecoveryCodes(password?: string) {
  return request
    .post<
      ApiResponse<{ codes: string[] }>
    >('/auth/2fa/recovery-codes/regenerate', password ? { password } : {})
    .then(res => res.data.data.codes);
}

export function passkeyRegistrationOptions(password?: string) {
  return request
    .post<
      ApiResponse<PasskeyOptions>
    >('/auth/2fa/passkey/register/options', password ? { password } : {})
    .then(res => res.data.data);
}

export function verifyPasskeyRegistration(payload: {
  challengeToken: string;
  name: string;
  credential: PasskeyCredentialPayload;
}) {
  return request
    .post<
      ApiResponse<{ credential: PasskeyCredential; recoveryCodes: string[] }>
    >('/auth/2fa/passkey/register/verify', payload)
    .then(res => res.data.data);
}

export function passkeyAuthenticationOptions() {
  return request
    .post<ApiResponse<PasskeyOptions>>('/auth/2fa/passkey/verify/options')
    .then(res => res.data.data);
}

export function verifyPasskeyAssertion(payload: {
  challengeToken: string;
  credential: PasskeyCredentialPayload;
}) {
  return request
    .post<ApiResponse<StepUpToken>>('/auth/2fa/passkey/verify', payload)
    .then(res => res.data.data);
}

export function removePasskey(id: number, password?: string) {
  return request
    .post<ApiResponse<BooleanVo>>(`/auth/2fa/passkey/${id}/remove`, password ? { password } : {})
    .then(res => res.data.data.value);
}

export interface SecondFactorApprovalSession {
  verificationId: string;
  userCode: string;
  status: string;
  expiresAt: string;
}

export function fetchVerificationSession(id: string) {
  return request
    .get<
      ApiResponse<SecondFactorApprovalSession>
    >(`/auth/2fa/verification-sessions/${encodeURIComponent(id)}`)
    .then(res => res.data.data);
}

export function approveVerificationSession(id: string) {
  return request
    .post<
      ApiResponse<BooleanVo>
    >(`/auth/2fa/verification-sessions/${encodeURIComponent(id)}/approve`)
    .then(res => res.data.data.value);
}
