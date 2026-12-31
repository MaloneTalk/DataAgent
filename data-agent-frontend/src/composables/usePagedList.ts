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

import { onScopeDispose, reactive, ref, shallowRef } from 'vue';
import { translate } from '@/i18n';

interface Pagination {
  page: number;
  pageSize: number;
}

interface PageResult<T> {
  items: T[];
  total: number;
}

export function usePagedList<T, Result extends PageResult<T> = PageResult<T>>(
  fetchPage: (pagination: Pagination) => Promise<Result>,
  options: { pageSize?: number; preserveRows?: boolean; onLoaded?: (result: Result) => void } = {},
) {
  const loading = ref(false);
  const error = ref('');
  const rows = shallowRef<T[]>([]);
  const page = reactive({ page: 1, pageSize: options.pageSize ?? 10, total: 0 });
  let requestId = 0;
  let disposed = false;

  const loadPage = async () => {
    if (disposed) return;
    const currentRequestId = ++requestId;
    loading.value = true;
    error.value = '';
    if (!options.preserveRows) rows.value = [];
    try {
      const result = await fetchPage({ page: page.page, pageSize: page.pageSize });
      if (currentRequestId !== requestId) return;
      rows.value = result.items;
      page.total = result.total;
      options.onLoaded?.(result);
    } catch (err) {
      if (currentRequestId !== requestId) return;
      if (!options.preserveRows) page.total = 0;
      error.value = err instanceof Error ? err.message : translate('errors.loadFailed');
    } finally {
      if (currentRequestId === requestId) loading.value = false;
    }
  };

  const handlePageChange = async (value: number) => {
    page.page = value;
    await loadPage();
  };

  const handleSizeChange = async (value: number) => {
    page.pageSize = value;
    page.page = 1;
    await loadPage();
  };

  const invalidate = () => {
    requestId++;
    loading.value = false;
  };

  onScopeDispose(() => {
    disposed = true;
    invalidate();
  });

  return { invalidate, loading, error, rows, page, loadPage, handlePageChange, handleSizeChange };
}
