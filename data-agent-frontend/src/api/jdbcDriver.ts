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

import request from './request';
import type { ApiResponse } from './request';
import type { BooleanVo } from './types';

export interface JdbcDriverArtifact {
  groupId: string;
  artifactId: string;
  version: string;
  classifier?: string | null;
  extension: string;
  fileName: string;
  sha256?: string | null;
  fileSize?: number | null;
}

export interface JdbcDriver {
  id: number;
  name: string;
  sourceType?: 'MAVEN' | 'UPLOAD' | null;
  originalFileName?: string | null;
  groupId?: string | null;
  artifactId?: string | null;
  version?: string | null;
  repositoryUrl?: string | null;
  driverClassName?: string | null;
  templateCode?: string | null;
  candidateDriverClasses: string[];
  status: 'INSTALLING' | 'PENDING_CONFIRM' | 'READY' | 'FAILED';
  errorCode?: string | null;
  errorMessage?: string | null;
  description?: string | null;
  sizeBytes: number;
  usageCount: number;
  artifacts: JdbcDriverArtifact[];
  creatorId?: number;
  createTime?: string;
  updateTime?: string;
}

export function getJdbcDriverRuntimeExtension() {
  return request
    .get<ApiResponse<BooleanVo>>('/jdbc-driver/runtime-extension')
    .then(res => res.data.data.value);
}

export function getJdbcDrivers() {
  return request.get<ApiResponse<JdbcDriver[]>>('/jdbc-driver').then(res => res.data.data);
}

export function getJdbcDriver(id: number) {
  return request.get<ApiResponse<JdbcDriver>>(`/jdbc-driver/${id}`).then(res => res.data.data);
}

export function installJdbcDriver(data: {
  coordinates: string;
  name?: string;
  driverClassName?: string;
  description?: string;
}) {
  return request.post<ApiResponse<JdbcDriver>>('/jdbc-driver', data).then(res => res.data.data);
}

export function uploadJdbcDriver(data: { file: File; name?: string; description?: string }) {
  const form = new FormData();
  form.append('file', data.file);
  if (data.name) form.append('name', data.name);
  if (data.description) form.append('description', data.description);
  return request
    .post<ApiResponse<JdbcDriver>>('/jdbc-driver/upload', form, { timeout: 120000 })
    .then(res => res.data.data);
}

export function confirmJdbcDriverClass(id: number, driverClassName: string) {
  return request
    .put<ApiResponse<JdbcDriver>>(`/jdbc-driver/${id}/driver-class`, { driverClassName })
    .then(res => res.data.data);
}

export function deleteJdbcDriver(id: number) {
  return request
    .delete<ApiResponse<BooleanVo>>(`/jdbc-driver/${id}`)
    .then(res => res.data.data.value);
}
