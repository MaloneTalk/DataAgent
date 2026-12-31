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

import { ref } from 'vue';
import { useDatasourceSelection } from '@/composables/useDatasourceSelection';
import { usePagedList } from '@/composables/usePagedList';
import {
  getRelationWorkspace,
  type LogicalTableRelationResponse,
  type RelationWorkspaceTableResponse,
} from '@/api/semantic';
import type { TableNodeLayout } from '../types';

const NODE_WIDTH = 280;
const HEADER_HEIGHT = 58;
const COLUMN_HEIGHT = 32;
const GAP_X = 72;
const GAP_Y = 40;
const COLUMNS_PER_ROW = 3;
const STATE_STORAGE_KEY = 'semantic-model:relation-manage-state';
const STATE_VERSION = 1;

interface RelationManageStateSnapshot {
  version: number;
  datasourceId?: number;
  page?: number;
  pageSize?: number;
}

function buildRelationLayouts(tables: RelationWorkspaceTableResponse[]): TableNodeLayout[] {
  const rowHeights: number[] = [];
  const preparedNodes = tables.map((table, index) => {
    const rowIndex = Math.floor(index / COLUMNS_PER_ROW);
    const columnIndex = index % COLUMNS_PER_ROW;
    const height = HEADER_HEIGHT + Math.max(table.columns.length, 1) * COLUMN_HEIGHT + 20;
    rowHeights[rowIndex] = Math.max(rowHeights[rowIndex] ?? 0, height);
    return { table, rowIndex, columnIndex, height };
  });

  return preparedNodes.map(node => {
    const rowOffset = rowHeights
      .slice(0, node.rowIndex)
      .reduce((sum, height) => sum + height + GAP_Y, 0);
    return {
      ...node.table,
      x: node.columnIndex * (NODE_WIDTH + GAP_X) + 32,
      y: rowOffset + 32,
      width: NODE_WIDTH,
      height: node.height,
    } satisfies TableNodeLayout;
  });
}

export function useRelationWorkspaceData() {
  const {
    list: datasourceList,
    loading: datasourceLoading,
    error: datasourceError,
    loadSelection,
    selectedDatasourceId,
  } = useDatasourceSelection();
  const relationRecords = ref<LogicalTableRelationResponse[]>([]);
  const {
    rows: relationNodes,
    page: workspacePage,
    loading: relationLoading,
    error: relationError,
    loadPage: loadRelationData,
    handlePageChange,
    handleSizeChange,
  } = usePagedList<
    TableNodeLayout,
    { items: TableNodeLayout[]; total: number; relations: LogicalTableRelationResponse[] }
  >(
    async pagination => {
      relationRecords.value = [];
      if (selectedDatasourceId.value === undefined)
        return {
          items: [] as TableNodeLayout[],
          total: 0,
          relations: [] as LogicalTableRelationResponse[],
        };
      const workspace = await getRelationWorkspace({
        datasourceId: selectedDatasourceId.value,
        ...pagination,
        sortOrder: 'asc',
      });
      return {
        items: buildRelationLayouts(workspace.nodes.items),
        total: workspace.nodes.total,
        relations: workspace.relations,
      };
    },
    {
      pageSize: 20,
      onLoaded: result => {
        relationRecords.value = result.relations;
      },
    },
  );

  function readManageStateSnapshot(): RelationManageStateSnapshot | null {
    try {
      const raw = globalThis.localStorage.getItem(STATE_STORAGE_KEY);
      if (!raw) return null;
      const snapshot = JSON.parse(raw) as RelationManageStateSnapshot;
      return snapshot.version === STATE_VERSION ? snapshot : null;
    } catch {
      return null;
    }
  }

  function persistManageStateSnapshot() {
    const snapshot: RelationManageStateSnapshot = {
      version: STATE_VERSION,
      datasourceId: selectedDatasourceId.value,
      page: workspacePage.page,
      pageSize: workspacePage.pageSize,
    };
    try {
      globalThis.localStorage.setItem(STATE_STORAGE_KEY, JSON.stringify(snapshot));
    } catch {
      // Browser storage can be unavailable in strict privacy modes.
    }
  }

  async function initializeDatasource() {
    const savedState = readManageStateSnapshot();
    await loadSelection(savedState?.datasourceId);
    const savedDatasource = datasourceList.value.find(item => item.id === savedState?.datasourceId);
    if (savedDatasource && typeof savedState?.page === 'number') {
      workspacePage.page = savedState.page;
    }
    if (typeof savedState?.pageSize === 'number') workspacePage.pageSize = savedState.pageSize;
    await loadRelationData();
    persistManageStateSnapshot();
  }

  return {
    datasourceList,
    datasourceLoading,
    datasourceError,
    selectedDatasourceId,
    relationLoading,
    relationError,
    relationNodes,
    relationRecords,
    workspacePage,
    handlePageChange,
    handleSizeChange,
    persistManageStateSnapshot,
    loadRelationData,
    initializeDatasource,
  };
}
