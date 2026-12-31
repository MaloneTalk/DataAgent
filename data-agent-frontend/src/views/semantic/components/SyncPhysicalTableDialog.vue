<!--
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
 -->

<script setup lang="ts">
  import { computed, nextTick, ref, watch } from 'vue';
  import { useI18n } from 'vue-i18n';
  import { usePagedList } from '@/composables/usePagedList';
  import { ElMessage } from 'element-plus';
  import {
    getPhysicalTableCandidatePage,
    syncTableSemantics,
    type PhysicalTableCandidateResponse,
  } from '@/api/semantic';
  import { buildSyncSummary } from '../utils';

  const { t } = useI18n();

  const props = defineProps<{
    modelValue: boolean;
    datasourceId: number | null;
  }>();

  const emit = defineEmits<{
    (e: 'update:modelValue', value: boolean): void;
    (e: 'synced', selectedTableNames: string[]): void;
  }>();

  const visible = computed({
    get: () => props.modelValue,
    set: value => emit('update:modelValue', value),
  });

  const submitting = ref(false);
  const keyword = ref('');
  const selectedTableNameSet = ref<Set<string>>(new Set());
  const {
    rows,
    page,
    loading,
    loadPage: loadCandidates,
    invalidate,
    handlePageChange,
    handleSizeChange,
  } = usePagedList<PhysicalTableCandidateResponse>(async pagination => {
    if (props.datasourceId === null) return { items: [], total: 0 };
    return getPhysicalTableCandidatePage({
      datasourceId: props.datasourceId,
      ...pagination,
      keyword: keyword.value.trim() || undefined,
      sortOrder: 'asc',
    });
  });
  const syncTableRef = ref();

  const resetState = () => {
    keyword.value = '';
    rows.value = [];
    selectedTableNameSet.value = new Set();
    page.page = 1;
    page.pageSize = 10;
    page.total = 0;
  };

  let restoringSelection = false;
  const syncCurrentPageSelection = async () => {
    restoringSelection = true;
    await nextTick();
    syncTableRef.value?.clearSelection?.();
    rows.value.forEach(row => {
      syncTableRef.value?.toggleRowSelection(
        row,
        selectedTableNameSet.value.has(row.tableName.trim().toLowerCase()),
      );
    });
    restoringSelection = false;
  };

  watch(rows, syncCurrentPageSelection);

  const handleSelectionChange = (selection: PhysicalTableCandidateResponse[]) => {
    if (restoringSelection) return;
    const currentPageNames = rows.value.map(item => item.tableName.trim().toLowerCase());
    currentPageNames.forEach(name => selectedTableNameSet.value.delete(name));
    selection.forEach(item => selectedTableNameSet.value.add(item.tableName.trim().toLowerCase()));
  };

  const handleConfirm = async () => {
    if (selectedTableNameSet.value.size === 0) {
      ElMessage.warning(t('semantic.sync.selectAtLeastOne'));
      return;
    }
    if (props.datasourceId === null) {
      return;
    }
    submitting.value = true;
    try {
      const selectedTableNames = Array.from(selectedTableNameSet.value);
      const result = await syncTableSemantics(props.datasourceId, selectedTableNames);
      ElMessage.success(buildSyncSummary(result));
      emit('synced', selectedTableNames);
      visible.value = false;
    } catch (err) {
      ElMessage.error((err as Error).message);
    } finally {
      submitting.value = false;
    }
  };

  watch(
    () => props.modelValue,
    async currentVisible => {
      if (!currentVisible) {
        invalidate();
        return;
      }
      resetState();
      await loadCandidates();
    },
  );
</script>

<template>
  <el-dialog
    v-model="visible"
    :title="t('semantic.sync.title')"
    width="860px"
    :close-on-click-modal="false"
  >
    <div class="sync-toolbar">
      <el-input
        v-model="keyword"
        clearable
        :placeholder="t('semantic.sync.searchPlaceholder')"
        @keyup.enter="handlePageChange(1)"
      />
      <el-button @click="handlePageChange(1)">{{ t('semantic.sync.search') }}</el-button>
    </div>

    <el-table
      ref="syncTableRef"
      v-loading="loading"
      :data="rows"
      @selection-change="handleSelectionChange"
    >
      <el-table-column type="selection" width="48" />
      <el-table-column prop="tableName" :label="t('semantic.sync.objectName')" min-width="220" />
      <el-table-column :label="t('common.type')" width="100" align="center">
        <template #default="{ row }">
          <el-tag :type="row.objectType === 'VIEW' ? 'warning' : 'info'" size="small">
            {{ row.objectType === 'VIEW' ? t('semantic.sync.view') : t('semantic.sync.table') }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column :label="t('semantic.sync.semanticLayer')" width="100" align="center">
        <template #default="{ row }">
          <el-tag :type="row.synced ? 'info' : 'success'" size="small">
            {{ row.synced ? t('semantic.sync.existing') : t('semantic.sync.pending') }}
          </el-tag>
        </template>
      </el-table-column>
    </el-table>

    <div class="pagination-wrap">
      <el-pagination
        background
        layout="total, sizes, prev, pager, next"
        :current-page="page.page"
        :page-size="page.pageSize"
        :page-sizes="[10, 20, 50]"
        :total="page.total"
        @current-change="handlePageChange"
        @size-change="handleSizeChange"
      />
    </div>

    <template #footer>
      <el-button @click="visible = false">{{ t('common.cancel') }}</el-button>
      <el-button type="primary" :loading="submitting" @click="handleConfirm">
        {{ t('semantic.sync.start') }}
      </el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
  .sync-toolbar {
    display: grid;
    grid-template-columns: minmax(240px, 1fr) auto;
    gap: 12px;
    margin-bottom: 16px;
  }
</style>
