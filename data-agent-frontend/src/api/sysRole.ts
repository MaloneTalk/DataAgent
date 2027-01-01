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
import type { PageResponse } from './types';

export interface RoleResponse {
  id: number;
  name: string;
  description: string;
  forceSecondFactor: boolean;
  createTime: string;
}

export interface RoleRequest {
  name: string;
  description: string;
  forceSecondFactor?: boolean;
}

export interface RowCondition {
  column: string;
  operator: 'EQ' | 'IN';
  source: 'FIXED' | 'CURRENT_USER_ID';
  values: string[];
}

export interface RowPolicy {
  mode: 'ALL' | 'FILTERED' | 'INVALID';
  conditions: RowCondition[];
}

export type RowColumnType = 'INTEGER' | 'TEXT' | 'UNAVAILABLE';
export type TableColumnTypes = Record<string, RowColumnType>;

export function canFilter(type: RowColumnType | undefined, source: RowCondition['source']) {
  return type === 'INTEGER' || (type === 'TEXT' && source === 'FIXED');
}

export interface RoleDataScopeRequest {
  datasourceId: number;
  tableNames: string[];
  hiddenColumns: Record<string, string[]>;
  rowPolicies: Record<string, RowPolicy>;
  scopeVersion: string;
}

export interface RoleCapabilityLog {
  id: number;
  operatorId: number | null;
  operatorName: string | null;
  beforeCodes: string[];
  afterCodes: string[];
  createTime: string;
}

export function listRoles() {
  return request.get<ApiResponse<RoleResponse[]>>('/sys/role').then(res => res.data.data);
}

export function createRole(payload: RoleRequest) {
  return request.post<ApiResponse<RoleResponse>>('/sys/role', payload).then(res => res.data.data);
}

export function updateRole(id: number, payload: RoleRequest) {
  return request
    .put<ApiResponse<RoleResponse>>(`/sys/role/${id}`, payload)
    .then(res => res.data.data);
}

export function deleteRole(id: number, disableInviteCodes = false) {
  return request
    .delete<ApiResponse<boolean>>(`/sys/role/${id}`, { params: { disableInviteCodes } })
    .then(res => res.data.data);
}

export function getActiveInviteCount(roleId: number) {
  return request
    .get<ApiResponse<number>>(`/sys/role/${roleId}/active-invite-count`)
    .then(res => res.data.data);
}

interface RoleDataScope extends RoleDataScopeRequest {
  columnTypes: Record<string, TableColumnTypes>;
}

export function getDataScope(roleId: number, datasourceId: number) {
  return request
    .get<ApiResponse<RoleDataScope>>(`/sys/role/${roleId}/data-scope`, { params: { datasourceId } })
    .then(res => res.data.data);
}

export function saveDataScope(roleId: number, payload: RoleDataScopeRequest) {
  return request
    .put<ApiResponse<null>>(`/sys/role/${roleId}/data-scope`, payload)
    .then(res => res.data.data);
}

export interface PermissionDefinition {
  code: string;
  name: string;
  module: string;
  superAdminOnly: boolean;
}

export interface PermissionPreset {
  code: string;
  name: string;
  description: string;
  codes: string[];
}

export function copyRole(sourceRoleId: number, payload: RoleRequest) {
  return request
    .post<ApiResponse<RoleResponse>>(`/sys/role/${sourceRoleId}/copy`, payload)
    .then(res => res.data.data);
}
export function getPermissionCatalog() {
  return request
    .get<ApiResponse<PermissionDefinition[]>>('/sys/permissions')
    .then(r => r.data.data);
}
export function getPermissionPresets() {
  return request
    .get<ApiResponse<PermissionPreset[]>>('/sys/permission-presets')
    .then(r => r.data.data);
}
export function getCapabilities(id: number) {
  return request.get<ApiResponse<string[]>>(`/sys/role/${id}/capabilities`).then(r => r.data.data);
}
export function saveCapabilities(id: number, codes: string[]) {
  return request.put(`/sys/role/${id}/capabilities`, { codes });
}

export function getCapabilityLogs(id: number, page: number, pageSize: number) {
  return request
    .get<ApiResponse<PageResponse<RoleCapabilityLog>>>(`/sys/role/${id}/capability-logs`, {
      params: { page, pageSize },
    })
    .then(r => r.data.data);
}
