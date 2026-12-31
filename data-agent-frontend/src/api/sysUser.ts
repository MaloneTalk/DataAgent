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
import type { BooleanVo, PageResponse } from './types';

export interface UserResponse {
  id: number;
  username: string;
  displayName: string;
  roleId: number; // 0=未分配角色
  superAdmin: boolean; // 是否超级管理员
  status: number; // 1=启用 0=禁用
  localLoginEnabled: boolean; // 是否允许本地密码登录
  createTime: string;
}

export interface UserCreateRequest {
  username: string;
  password: string;
  displayName: string;
  roleId: number;
}

export interface UserUpdateRequest {
  displayName: string;
}

export type BatchUsernameMode = 'GENERATED' | 'LIST';
export type BatchPasswordMode = 'UNIFORM' | 'PREFIX';

export interface BatchCreateAccount {
  username: string;
  displayName?: string;
}

export interface BatchCreateUserRequest {
  roleId: number;
  usernameMode: BatchUsernameMode;
  usernamePrefix?: string;
  count?: number;
  displayNamePrefix?: string;
  accounts?: BatchCreateAccount[];
  passwordMode: BatchPasswordMode;
  password?: string;
  passwordPrefix?: string;
}

export interface BatchCreatedUserResponse {
  username: string;
  displayName: string;
  initialPassword: string;
}

/** 对应用户列表分页查询参数。 */
export interface UserQueryParams {
  page?: number;
  pageSize?: number;
  sortOrder?: 'asc' | 'desc';
  status?: number;
}

export function listUsers(params?: UserQueryParams) {
  return request
    .get<ApiResponse<PageResponse<UserResponse>>>('/sys/user', { params })
    .then(res => res.data.data);
}

export function createUser(payload: UserCreateRequest) {
  return request.post<ApiResponse<UserResponse>>('/sys/user', payload).then(res => res.data.data);
}

export function batchCreateUsers(payload: BatchCreateUserRequest) {
  return request
    .post<ApiResponse<BatchCreatedUserResponse[]>>('/sys/user/batch', payload)
    .then(res => res.data.data);
}

export function updateUser(id: number, payload: UserUpdateRequest) {
  return request
    .put<ApiResponse<UserResponse>>(`/sys/user/${id}`, payload)
    .then(res => res.data.data);
}

export function resetPassword(id: number, newPassword: string) {
  return request
    .put<ApiResponse<BooleanVo>>(`/sys/user/${id}/password`, { newPassword })
    .then(res => res.data.data);
}

export function updateStatus(id: number, status: number) {
  return request
    .put<ApiResponse<BooleanVo>>(`/sys/user/${id}/status`, null, {
      params: { status },
    })
    .then(res => res.data.data);
}

export function batchUpdateStatus(ids: number[], status: number) {
  return request
    .put<ApiResponse<number>>('/sys/user/batch-status', { ids, status })
    .then(res => res.data.data);
}

export function updateLocalLogin(id: number, enabled: boolean) {
  return request
    .put<ApiResponse<UserResponse>>(`/sys/user/${id}/local-login`, { enabled })
    .then(res => res.data.data);
}

export function assignRole(id: number, roleId: number) {
  return request.put(`/sys/user/${id}/role`, { roleId });
}
