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
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

import request from './request';
import type { ApiResponse } from './request';
import type { BooleanVo, PageResponse } from './types';

export const metricCalculationTypeLabels = {
  EXPRESSION: 'metric.calculationType.EXPRESSION',
  DISTINCT_COUNT: 'metric.calculationType.DISTINCT_COUNT',
  RATIO: 'metric.calculationType.RATIO',
  SNAPSHOT: 'metric.calculationType.SNAPSHOT',
} as const;

export const metricValueTypeLabels = {
  NUMBER: 'metric.valueType.NUMBER',
  MONEY: 'metric.valueType.MONEY',
  PERCENT: 'metric.valueType.PERCENT',
} as const;

export type MetricCalculationType = keyof typeof metricCalculationTypeLabels;
export type MetricValueType = keyof typeof metricValueTypeLabels;
export type MetricDefinitionType = 'SQL' | 'FORMULA';

export interface MetricInfo {
  id: number;
  datasourceId: number;
  metricKey: string;
  name: string;
  aliases: string | null;
  definitionType: MetricDefinitionType;
  sourceTableId: number | null;
  measureExpr: string | null;
  filters: string | null;
  timeField: string | null;
  calculationType: MetricCalculationType;
  valueType: MetricValueType | null;
  unit: string | null;
  /** 十进制字符串，避免 DECIMAL(24,12) 经 JavaScript number 丢失精度。 */
  resultMultiplier: string;
  currencyCode: string | null;
  description: string | null;
  createTime: string;
  updateTime: string;
}

export interface MetricCreateRequest extends MetricUpdateRequest {
  datasourceId: number;
  metricKey: string;
}

/** 更新不允许修改 metricKey。 */
export interface MetricUpdateRequest {
  name: string;
  definitionType?: MetricDefinitionType;
  sourceTableId?: number | null;
  aliases?: string;
  measureExpr?: string;
  filters?: string;
  timeField?: string;
  calculationType?: MetricCalculationType;
  valueType?: MetricValueType;
  unit?: string;
  resultMultiplier?: string;
  currencyCode?: string;
  description?: string;
}

/** 对应后端 MetricQueryDto。 */
export interface MetricQueryParams {
  datasourceId: number;
  page?: number;
  pageSize?: number;
  sortOrder?: 'asc' | 'desc';
}

export function listMetrics(params?: MetricQueryParams) {
  return request
    .get<ApiResponse<PageResponse<MetricInfo>>>('/metric', { params })
    .then(res => res.data.data);
}

export function createMetric(data: MetricCreateRequest) {
  return request.post<ApiResponse<MetricInfo>>('/metric', data).then(res => res.data.data);
}

export function updateMetric(id: number, data: MetricUpdateRequest) {
  return request.put<ApiResponse<MetricInfo>>(`/metric/${id}`, data).then(res => res.data.data);
}

export function deleteMetric(id: number) {
  return request.delete<ApiResponse<BooleanVo>>(`/metric/${id}`).then(res => res.data.data);
}

export interface MetricDependencyNode {
  id: string;
  type: 'SQL' | 'FORMULA' | 'COLUMN';
  key: string;
  name: string;
  expression: string | null;
}

export interface MetricDependencyGraph {
  rootId: string;
  nodes: MetricDependencyNode[];
  edges: { source: string; target: string }[];
  usedBy: MetricDependencyNode[];
  definitionHash: string;
}

export function getMetricDependencies(id: number) {
  return request
    .get<ApiResponse<MetricDependencyGraph>>(`/metric/${id}/dependencies`)
    .then(res => res.data.data);
}
