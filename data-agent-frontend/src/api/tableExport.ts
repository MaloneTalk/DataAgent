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

import request from './request';
import type { ApiResponse } from './request';
import type { PageResponse } from './types';
import { downloadBlob } from '@/utils/download';

export interface TableExportResponse {
  id: string;
  title: string;
  rowCount: number;
  sessionId: string;
  createTime: string;
  resultId: string | null;
  format: 'csv' | 'xlsx' | 'json';
  downloadUrl: string;
  legacy: boolean;
}

export interface TableExportPageQuery {
  sessionId?: string;
  page?: number;
  pageSize?: number;
  legacy?: boolean;
}

export function getTableExports(query: TableExportPageQuery) {
  return request
    .get<ApiResponse<PageResponse<TableExportResponse>>>('/table-exports', {
      params: query,
    })
    .then(res => res.data.data);
}

export function deleteResultAttachment(sessionId: string, resultId: string, format: string) {
  return request
    .delete<ApiResponse<boolean>>(`/table-exports/results/${resultId}/${format}`, {
      params: { sessionId },
    })
    .then(res => res.data.data);
}

export async function downloadTableExport(sessionId: string, id: string) {
  return downloadFile(`/table-exports/${id}/download`, id, sessionId);
}

export async function downloadResultFile(sessionId: string, id: string, format?: string) {
  return downloadFile(`/results/${id}/download`, id, sessionId, format);
}

async function downloadFile(url: string, id: string, sessionId: string, format?: string) {
  const response = await request.get<Blob>(url, {
    responseType: 'blob',
    params: { sessionId, format },
  });
  const type = response.data.type;
  const extension = type.includes('spreadsheetml')
    ? 'xlsx'
    : type.includes('json')
      ? 'json'
      : 'csv';
  const disposition = String(response.headers['content-disposition'] || '');
  const encoded = disposition.match(/filename\*=UTF-8''([^;]+)/i)?.[1];
  let filename = disposition.match(/filename="([^"]+)"/i)?.[1] || `${id}.${extension}`;
  if (encoded) {
    try {
      filename = decodeURIComponent(encoded);
    } catch {
      // Keep the fallback filename when the response header is malformed.
    }
  }
  downloadBlob(filename, response.data);
}
