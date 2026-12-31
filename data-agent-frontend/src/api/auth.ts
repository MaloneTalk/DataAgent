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

export interface UserInfoResponse {
  userId: number;
  username: string;
  displayName: string;
  roleId: number;
  roleName: string | null;
  superAdmin: boolean;
  mustChangePassword: boolean;
  localLoginEnabled: boolean;
  createTime: string;
  permissions: string[];
}

export interface ProfileUpdateRequest {
  displayName: string;
}

export interface LocalLoginUpdateRequest {
  enabled: boolean;
}

export interface LoginResponse {
  token: string;
  user: UserInfoResponse;
}

export interface LoginRequest {
  username: string;
  password: string;
}

export interface ChangePasswordRequest {
  oldPassword: string;
  newPassword: string;
}

export interface RegisterRequest {
  inviteCode: string;
  username: string;
  password: string;
  displayName: string;
}

export interface RegisterResponse {
  id: number;
  username: string;
  displayName: string;
  roleId: number;
  superAdmin: boolean;
  status: number;
  createTime: string;
}

export interface SetupStatusResponse {
  initialized: boolean;
}

export interface SetupAdminRequest {
  username: string;
  password: string;
  displayName: string;
}

export interface ThirdPartyProvider {
  provider: string;
  displayName: string;
  iconUrl: string | null;
}

export interface UserIdentity {
  id: number;
  provider: string;
  providerDisplayName: string;
  externalDisplayName: string | null;
  createTime: string;
}

export interface ThirdPartyAuthorizeResponse {
  authorizeUrl: string;
}

export function login(payload: LoginRequest) {
  return request
    .post<ApiResponse<LoginResponse>>('/auth/login', payload)
    .then(res => res.data.data);
}

export function register(payload: RegisterRequest) {
  return request
    .post<ApiResponse<RegisterResponse>>('/auth/register', payload)
    .then(res => res.data.data);
}

export function fetchMe() {
  return request.get<ApiResponse<UserInfoResponse>>('/auth/me').then(res => res.data.data);
}

export function fetchSetupStatus() {
  return request
    .get<ApiResponse<SetupStatusResponse>>('/auth/setup-status')
    .then(res => res.data.data);
}

export function setupInitialAdmin(payload: SetupAdminRequest) {
  return request
    .post<ApiResponse<RegisterResponse>>('/auth/setup', payload)
    .then(res => res.data.data);
}

export function changePassword(payload: ChangePasswordRequest) {
  return request
    .post<ApiResponse<BooleanVo>>('/auth/change-password', payload)
    .then(res => res.data.data);
}

export function updateProfile(payload: ProfileUpdateRequest) {
  return request.put<ApiResponse<UserInfoResponse>>('/profile', payload).then(res => res.data.data);
}

export function updateLocalLoginEnabled(payload: LocalLoginUpdateRequest) {
  return request
    .put<ApiResponse<UserInfoResponse>>('/profile/local-login', payload)
    .then(res => res.data.data);
}

export function fetchThirdPartyProviders() {
  return request
    .get<ApiResponse<ThirdPartyProvider[]>>('/auth/providers')
    .then(res => res.data.data);
}

export function thirdPartyLoginUrl(provider: string) {
  return `/api/auth/oauth/${encodeURIComponent(provider)}/login`;
}

export function exchangeThirdPartyCode(code: string) {
  return request
    .post<ApiResponse<LoginResponse>>('/auth/oauth/exchange', { code })
    .then(res => res.data.data);
}

export function fetchUserIdentities() {
  return request.get<ApiResponse<UserIdentity[]>>('/auth/bindings').then(res => res.data.data);
}

export function bindThirdPartyAccount(provider: string) {
  return request
    .post<
      ApiResponse<ThirdPartyAuthorizeResponse>
    >(`/auth/oauth/${encodeURIComponent(provider)}/bind`)
    .then(res => res.data.data);
}

export function unbindThirdPartyAccount(provider: string) {
  return request
    .delete<ApiResponse<BooleanVo>>(`/auth/bindings/${encodeURIComponent(provider)}`)
    .then(res => res.data.data.value);
}
