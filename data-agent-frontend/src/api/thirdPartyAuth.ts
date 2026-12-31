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

export type ThirdPartyAuthStatus = 'ACTIVE' | 'INACTIVE';

export interface ThirdPartyAuthProvider {
  id: number;
  code: string;
  displayName: string;
  iconUrl: string | null;
  status: ThirdPartyAuthStatus;
  adapter: string;
  authorizationUri: string;
  tokenUri: string;
  userInfoUri: string;
  clientId: string;
  clientSecretConfigured: boolean;
  scopes: string | null;
  tokenRequestFormat: string;
  tokenAuthMethod: string;
  tokenClientIdParam: string;
  tokenClientSecretParam: string;
  tokenGrantTypeParam: string;
  tokenRedirectUriParam: string;
  tokenAccessTokenField: string;
  userInfoTokenHeader: string;
  userInfoTokenPrefix: string;
  subjectFields: string;
  displayNameFields: string | null;
  description: string | null;
  callbackUrl: string;
  createTime: string;
  updateTime: string;
}

export interface ThirdPartyAuthProviderRequest {
  code: string;
  displayName: string;
  iconUrl: string;
  authorizationUri: string;
  tokenUri: string;
  userInfoUri: string;
  clientId: string;
  clientSecret: string;
  scopes: string;
  tokenRequestFormat: string;
  tokenAuthMethod: string;
  tokenClientIdParam: string;
  tokenClientSecretParam: string;
  tokenGrantTypeParam: string;
  tokenRedirectUriParam: string;
  tokenAccessTokenField: string;
  userInfoTokenHeader: string;
  userInfoTokenPrefix: string;
  subjectFields: string;
  displayNameFields: string;
  description: string;
  adapter?: string;
  clearClientSecret?: boolean;
}

export function previewThirdPartyAuthCallbackUrl(code: string) {
  return request
    .get<ApiResponse<string>>('/sys/third-party-auth/callback-url', { params: { code } })
    .then(res => res.data.data);
}

export function listThirdPartyAuthProviders() {
  return request
    .get<ApiResponse<ThirdPartyAuthProvider[]>>('/sys/third-party-auth')
    .then(res => res.data.data);
}

export function createThirdPartyAuthProvider(payload: ThirdPartyAuthProviderRequest) {
  return request
    .post<ApiResponse<ThirdPartyAuthProvider>>('/sys/third-party-auth', payload)
    .then(res => res.data.data);
}

export function updateThirdPartyAuthProvider(id: number, payload: ThirdPartyAuthProviderRequest) {
  return request
    .put<ApiResponse<ThirdPartyAuthProvider>>(`/sys/third-party-auth/${id}`, payload)
    .then(res => res.data.data);
}

export function deleteThirdPartyAuthProvider(id: number) {
  return request
    .delete<ApiResponse<BooleanVo>>(`/sys/third-party-auth/${id}`)
    .then(res => res.data.data.value);
}

export function enableThirdPartyAuthProvider(id: number) {
  return request
    .put<ApiResponse<BooleanVo>>(`/sys/third-party-auth/${id}/enable`)
    .then(res => res.data.data.value);
}

export function disableThirdPartyAuthProvider(id: number) {
  return request
    .put<ApiResponse<BooleanVo>>(`/sys/third-party-auth/${id}/disable`)
    .then(res => res.data.data.value);
}
