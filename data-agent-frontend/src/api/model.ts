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
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

import request from './request';
import type { ApiResponse } from './request';
import type { BooleanVo } from './types';

export interface ModelProviderDescriptor {
  provider: string;
  requiresApiKey: boolean;
  supportsBaseUrl: boolean;
  supportsThinking: boolean;
}

export interface ModelEndpoint {
  id: number;
  name: string;
  provider: string;
  baseUrl?: string | null;
  status: string;
  description?: string | null;
  createTime?: string | null;
  updateTime?: string | null;
}

export interface ModelEndpointOption {
  id: number;
  name: string;
  provider: string;
  baseUrl?: string | null;
}

export interface ModelEndpointRequest {
  name: string;
  provider: string;
  baseUrl?: string;
  description?: string;
}

export interface ModelConfig {
  id: number;
  name: string;
  endpointId: number;
  endpointName?: string | null;
  provider?: string | null;
  baseUrl?: string | null;
  modelName: string;
  hasApiKey: boolean;
  thinkingEnabled?: boolean | null;
  status: string;
  description?: string | null;
  createTime?: string | null;
  updateTime?: string | null;
}

export interface ModelConfigRequest {
  name: string;
  endpointId: number;
  modelName: string;
  apiKey?: string;
  clearApiKey?: boolean;
  thinkingEnabled?: boolean;
  description?: string;
}

export interface ModelConfigTestRequest {
  configId?: number;
  endpointId: number;
  modelName: string;
  apiKey?: string;
  thinkingEnabled?: boolean;
}

export interface ModelTestResult {
  success: boolean;
  message: string;
  latencyMs?: number | null;
}

export interface AvailableModel {
  id: number;
  name: string;
  provider: string;
  modelName: string;
  shared: boolean;
}

export function fetchProviders() {
  return request
    .get<ApiResponse<ModelProviderDescriptor[]>>('/model-config/providers')
    .then(res => res.data.data);
}

export function fetchAvailableModels() {
  return request
    .get<ApiResponse<AvailableModel[]>>('/model-config/available')
    .then(res => res.data.data);
}

export function fetchModelEndpoints() {
  return request.get<ApiResponse<ModelEndpoint[]>>('/model-endpoint').then(res => res.data.data);
}

export function createModelEndpoint(payload: ModelEndpointRequest) {
  return request
    .post<ApiResponse<ModelEndpoint>>('/model-endpoint', payload)
    .then(res => res.data.data);
}

export function updateModelEndpoint(id: number, payload: ModelEndpointRequest) {
  return request
    .put<ApiResponse<ModelEndpoint>>(`/model-endpoint/${id}`, payload)
    .then(res => res.data.data);
}

export function deleteModelEndpoint(id: number) {
  return request
    .delete<ApiResponse<BooleanVo>>(`/model-endpoint/${id}`)
    .then(res => res.data.data.value);
}

export function enableModelEndpoint(id: number) {
  return request
    .put<ApiResponse<BooleanVo>>(`/model-endpoint/${id}/enable`)
    .then(res => res.data.data.value);
}

export function disableModelEndpoint(id: number) {
  return request
    .put<ApiResponse<BooleanVo>>(`/model-endpoint/${id}/disable`)
    .then(res => res.data.data.value);
}

export function fetchModelEndpointOptions() {
  return request
    .get<ApiResponse<ModelEndpointOption[]>>('/model-endpoint/options')
    .then(res => res.data.data);
}

export function fetchSharedModels() {
  return request.get<ApiResponse<ModelConfig[]>>('/model-config/shared').then(res => res.data.data);
}

export function createSharedModel(payload: ModelConfigRequest) {
  return request
    .post<ApiResponse<ModelConfig>>('/model-config/shared', payload)
    .then(res => res.data.data);
}

export function updateSharedModel(id: number, payload: ModelConfigRequest) {
  return request
    .put<ApiResponse<ModelConfig>>(`/model-config/shared/${id}`, payload)
    .then(res => res.data.data);
}

export function deleteSharedModel(id: number) {
  return request
    .delete<ApiResponse<BooleanVo>>(`/model-config/shared/${id}`)
    .then(res => res.data.data.value);
}

export function enableSharedModel(id: number) {
  return request
    .put<ApiResponse<BooleanVo>>(`/model-config/shared/${id}/enable`)
    .then(res => res.data.data.value);
}

export function disableSharedModel(id: number) {
  return request
    .put<ApiResponse<BooleanVo>>(`/model-config/shared/${id}/disable`)
    .then(res => res.data.data.value);
}

export function testSharedModel(payload: ModelConfigTestRequest) {
  return request
    .post<ApiResponse<ModelTestResult>>('/model-config/shared/test', payload)
    .then(res => res.data.data);
}

export function fetchMyModels() {
  return request.get<ApiResponse<ModelConfig[]>>('/model-config/mine').then(res => res.data.data);
}

export function createMyModel(payload: ModelConfigRequest) {
  return request
    .post<ApiResponse<ModelConfig>>('/model-config/mine', payload)
    .then(res => res.data.data);
}

export function updateMyModel(id: number, payload: ModelConfigRequest) {
  return request
    .put<ApiResponse<ModelConfig>>(`/model-config/mine/${id}`, payload)
    .then(res => res.data.data);
}

export function deleteMyModel(id: number) {
  return request
    .delete<ApiResponse<BooleanVo>>(`/model-config/mine/${id}`)
    .then(res => res.data.data.value);
}

export function enableMyModel(id: number) {
  return request
    .put<ApiResponse<BooleanVo>>(`/model-config/mine/${id}/enable`)
    .then(res => res.data.data.value);
}

export function disableMyModel(id: number) {
  return request
    .put<ApiResponse<BooleanVo>>(`/model-config/mine/${id}/disable`)
    .then(res => res.data.data.value);
}

export function testMyModel(payload: ModelConfigTestRequest) {
  return request
    .post<ApiResponse<ModelTestResult>>('/model-config/mine/test', payload)
    .then(res => res.data.data);
}
