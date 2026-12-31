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

import request, { type ApiResponse } from './request';
import type { PageResponse } from './types';

export interface PhysicalTableCandidateResponse {
  tableName: string;
  objectType: 'TABLE' | 'VIEW';
  synced: boolean;
}

export interface TableSemanticResponse {
  id: number | null;
  tableName: string;
  objectType: 'TABLE' | 'VIEW';
  domain: string | null;
  tableDescription: string | null;
  dataGranularity: string | null;
  businessKeyColumns: string[] | null;
  businessKeyInvalidReason: string | null;
  isVisible: boolean;
  hasPhysicalTable: boolean;
  invalidReason: string | null;
  updateTime: string | null;
}

export type TableSemanticInfo = TableSemanticResponse;

export type ColumnSemanticType = 'IDENTIFIER' | 'DIMENSION' | 'MEASURE' | 'TIME' | 'LOCATION';

export interface ColumnSemanticResponse {
  id: number | null;
  columnName: string;
  columnDescription: string | null;
  semanticType: ColumnSemanticType | null;
  typeName: string | null;
  primaryKey: boolean | null;
  indexInfo: string | null;
  isVisible: boolean;
  hasPhysicalColumn: boolean;
  effective: boolean;
  invalidReason: string | null;
  updateTime: string | null;
}

export type ColumnSemanticInfo = ColumnSemanticResponse;

export type LogicalTableRelationType =
  | 'foreign_key'
  | 'one_to_one'
  | 'one_to_many'
  | 'many_to_one'
  | 'many_to_many';
export type EditableLogicalTableRelationType = Exclude<LogicalTableRelationType, 'foreign_key'>;

export interface SyncTableResult {
  tableName: string;
  physicalTableFound: boolean;
  tableAdded: boolean;
  tableReactivated: boolean;
  tableUpdated: boolean;
  tableMarkedAsMissing: boolean;
  addedColumns: number;
  reactivatedColumns: number;
  updatedColumns: number;
  missingColumnsMarked: number;
  message: string;
}

export interface SyncTableSemanticsResponse {
  addedTables: number;
  reactivatedTables: number;
  updatedTables: number;
  missingTablesMarked: number;
  addedColumns: number;
  reactivatedColumns: number;
  updatedColumns: number;
  missingColumnsMarked: number;
  results: SyncTableResult[];
}

export interface LogicalTableRelationResponse {
  id: number;
  datasourceId: number;
  source: 'physical' | 'logical';
  sourceTableName: string;
  sourceColumnNames: string[];
  targetTableName: string;
  targetColumnNames: string[];
  relationType: LogicalTableRelationType;
  description: string | null;
  enabled: boolean;
  invalidReason: string | null;
  forwardJoinWarnings: string[];
  reverseJoinWarnings: string[];
  createTime: string | null;
  updateTime: string | null;
}

export interface RelationWorkspaceColumnResponse {
  columnName: string;
  description: string | null;
  typeName: string | null;
  primaryKey: boolean | null;
  operable: boolean;
  invalidReason: string | null;
}

export interface RelationWorkspaceTableResponse {
  tableName: string;
  objectType: 'TABLE' | 'VIEW';
  domain: string | null;
  description: string | null;
  operable: boolean;
  invalidReason: string | null;
  columns: RelationWorkspaceColumnResponse[];
}

export interface RelationWorkspaceResponse {
  nodes: PageResponse<RelationWorkspaceTableResponse>;
  relations: LogicalTableRelationResponse[];
}

export interface TableSemanticPageQuery {
  datasourceId: number;
  page?: number;
  pageSize?: number;
  keyword?: string;
  sortOrder?: 'asc' | 'desc';
}

export type ColumnSemanticPageQuery = TableSemanticPageQuery;
export interface TableSemanticUpdateRequest {
  datasourceId: number;
  tableName: string;
  domain?: string;
  tableDescription?: string;
  dataGranularity?: string;
  businessKeyColumns?: string[];
  isVisible: boolean;
}

export interface ColumnSemanticUpdateRequest {
  datasourceId: number;
  columnName: string;
  columnDescription?: string;
  semanticType?: ColumnSemanticType;
  isVisible: boolean;
}

export interface BindLogicalTableRelationRequest {
  datasourceId: number;
  sourceColumnNames: string[];
  targetTableName: string;
  targetColumnNames: string[];
  relationType: EditableLogicalTableRelationType;
  description: string;
  enabled: boolean;
}

export interface UpdateLogicalTableRelationRequest extends BindLogicalTableRelationRequest {
  relationId: number;
}

export interface UpdateLogicalTableRelationEnabledRequest {
  datasourceId: number;
  relationId: number;
  enabled: boolean;
}

export function getTableSemanticPage(query: TableSemanticPageQuery) {
  return request
    .get<ApiResponse<PageResponse<TableSemanticInfo>>>('/semantic/tables', {
      params: query,
    })
    .then(res => res.data.data);
}

export function getPhysicalTableCandidatePage(query: TableSemanticPageQuery) {
  return request
    .get<
      ApiResponse<PageResponse<PhysicalTableCandidateResponse>>
    >('/semantic/tables/sync/candidates', { params: query })
    .then(res => res.data.data);
}

export function updateTableSemantic(data: TableSemanticUpdateRequest) {
  return request.put<ApiResponse<boolean>>('/semantic/tables', data).then(res => res.data.data);
}

export function resetTableSemantic(datasourceId: number, tableName: string) {
  return request
    .delete<ApiResponse<boolean>>('/semantic/tables', {
      params: { datasourceId, tableName },
    })
    .then(res => res.data.data);
}

export function syncTableSemantics(datasourceId: number, tableNames: string[]) {
  return request
    .post<ApiResponse<SyncTableSemanticsResponse>>('/semantic/tables/sync', {
      datasourceId,
      tableNames,
    })
    .then(res => res.data.data);
}

export function refreshPhysicalStatus(datasourceId: number) {
  return request
    .post<ApiResponse<SyncTableSemanticsResponse>>('/semantic/tables/sync/physical-status', {
      datasourceId,
    })
    .then(res => res.data.data);
}

export function getRelationWorkspace(query: TableSemanticPageQuery) {
  return request
    .get<ApiResponse<RelationWorkspaceResponse>>('/semantic/tables/relations/workspace', {
      params: query,
    })
    .then(res => res.data.data);
}

export function getColumnSemanticPage(tableName: string, query: ColumnSemanticPageQuery) {
  return request
    .get<
      ApiResponse<PageResponse<ColumnSemanticInfo>>
    >(`/semantic/tables/columns/${encodeURIComponent(tableName)}`, { params: query })
    .then(res => res.data.data);
}

export function updateColumnSemantic(tableName: string, data: ColumnSemanticUpdateRequest) {
  return request
    .put<ApiResponse<boolean>>(`/semantic/tables/columns/${encodeURIComponent(tableName)}`, data)
    .then(res => res.data.data);
}

export function resetColumnSemantic(datasourceId: number, tableName: string, columnName: string) {
  return request
    .delete<ApiResponse<boolean>>(`/semantic/tables/columns/${encodeURIComponent(tableName)}`, {
      params: { datasourceId, columnName },
    })
    .then(res => res.data.data);
}

export function createLogicalRelation(tableName: string, data: BindLogicalTableRelationRequest) {
  return request
    .post<
      ApiResponse<LogicalTableRelationResponse>
    >(`/semantic/tables/relations/${encodeURIComponent(tableName)}`, data)
    .then(res => res.data.data);
}

export function updateLogicalRelation(tableName: string, data: UpdateLogicalTableRelationRequest) {
  return request
    .put<
      ApiResponse<LogicalTableRelationResponse>
    >(`/semantic/tables/relations/${encodeURIComponent(tableName)}`, data)
    .then(res => res.data.data);
}

export function updateLogicalRelationEnabled(
  tableName: string,
  data: UpdateLogicalTableRelationEnabledRequest,
) {
  return request
    .put<
      ApiResponse<boolean>
    >(`/semantic/tables/relations/${encodeURIComponent(tableName)}/enabled`, data)
    .then(res => res.data.data);
}

export function deleteLogicalRelation(datasourceId: number, tableName: string, relationId: number) {
  return request
    .delete<
      ApiResponse<boolean>
    >(`/semantic/tables/relations/${encodeURIComponent(tableName)}/${relationId}`, { params: { datasourceId } })
    .then(res => res.data.data);
}
