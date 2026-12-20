/*
 * Copyright (C) 2026 github.com/MaloneTalk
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

import request from './request';
import type { ApiResponse } from './request';
import type { BooleanVo, PageResponse } from './types';

export interface InviteCodeResponse {
  id: number;
  code: string;
  roleId: number;
  roleName: string | null;
  maxUses: number;
  usedCount: number;
  expireTime: string | null;
  status: number;
  createTime: string;
}

export interface InviteCodeCreateRequest {
  roleId: number;
  maxUses: number;
  expireTime?: string | null;
}

export interface InviteCodeQueryParams {
  page?: number;
  pageSize?: number;
  sortOrder?: 'asc' | 'desc';
  roleId?: number;
  status?: number;
}

export function listInviteCodes(params?: InviteCodeQueryParams) {
  return request
    .get<ApiResponse<PageResponse<InviteCodeResponse>>>('/sys/invite-code', { params })
    .then(res => res.data.data);
}

export function createInviteCode(payload: InviteCodeCreateRequest) {
  return request
    .post<ApiResponse<InviteCodeResponse>>('/sys/invite-code', payload)
    .then(res => res.data.data);
}

export function updateInviteCodeStatus(id: number, status: number) {
  return request
    .put<ApiResponse<BooleanVo>>(`/sys/invite-code/${id}/status`, null, {
      params: { status },
    })
    .then(res => res.data.data);
}
