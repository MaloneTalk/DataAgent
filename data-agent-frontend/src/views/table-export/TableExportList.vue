<!--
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
 -->

<script setup lang="ts">
  import { ref, onMounted } from 'vue';
  import { toRefs } from 'vue';
  import { useUserStore } from '@/stores/user';
  import { usePagedList } from '@/composables/usePagedList';
  import { ElMessage } from 'element-plus';
  import { useI18n } from 'vue-i18n';
  import {
    deleteResultAttachment,
    downloadResultFile,
    downloadTableExport,
    getTableExports,
    type TableExportResponse,
  } from '@/api/tableExport';
  import { formatDateTime } from '@/utils/dateTime';

  const { t } = useI18n();
  const userStore = useUserStore();

  const sessionId = ref('');
  const legacy = ref(false);

  const {
    rows: exports,
    loading,
    page: pagination,
    loadPage: fetchExports,
    handlePageChange,
    handleSizeChange,
  } = usePagedList<TableExportResponse>(pagination =>
    getTableExports({
      ...pagination,
      sessionId: sessionId.value.trim() || undefined,
      legacy: legacy.value,
    }),
  );
  const { page, pageSize, total } = toRefs(pagination);

  function handleSearch() {
    page.value = 1;
    fetchExports();
  }

  function handleReset() {
    sessionId.value = '';
    page.value = 1;
    fetchExports();
  }

  async function handleDownload(row: TableExportResponse) {
    try {
      if (row.legacy) await downloadTableExport(row.sessionId, row.id);
      else if (row.resultId) await downloadResultFile(row.sessionId, row.resultId, row.format);
    } catch {
      // request interceptor shows the error message.
    }
  }

  async function handleDelete(row: TableExportResponse) {
    if (row.legacy || !row.resultId) return;
    try {
      await deleteResultAttachment(row.sessionId, row.resultId, row.format);
      ElMessage.success(t('asset.tableExport.deleteSuccess'));
      fetchExports();
    } catch {
      // request interceptor shows the error message.
    }
  }

  onMounted(() => {
    fetchExports();
  });
</script>

<template>
  <div>
    <div class="page-header">
      <h2 class="page-title">{{ t('asset.tableExport.title') }}</h2>
    </div>

    <div class="search-bar">
      <el-radio-group v-model="legacy" @change="handleSearch">
        <el-radio-button :value="false">{{ t('asset.tableExport.tabResult') }}</el-radio-button>
        <el-radio-button :value="true">{{ t('asset.tableExport.tabLegacy') }}</el-radio-button>
      </el-radio-group>
      <el-input
        v-model="sessionId"
        placeholder="Session ID"
        clearable
        style="width: 240px"
        @keyup.enter="handleSearch"
      />
      <el-button type="primary" :loading="loading" @click="handleSearch">
        {{ t('asset.tableExport.search') }}
      </el-button>
      <el-button @click="handleReset">{{ t('common.reset') }}</el-button>
    </div>

    <el-alert
      v-if="legacy && !userStore.userInfo?.superAdmin"
      :title="t('errors.codes.LEGACY_EXPORT_DOWNLOAD_FORBIDDEN')"
      type="info"
      :closable="false"
    />
    <el-table v-loading="loading" :data="exports" style="width: 100%">
      <el-table-column
        :label="t('asset.tableExport.columns.title')"
        prop="title"
        min-width="180"
        show-overflow-tooltip
      />
      <el-table-column :label="t('common.format')" width="90">
        <template #default="{ row }">{{ row.format.toUpperCase() }}</template>
      </el-table-column>
      <el-table-column
        v-if="!legacy"
        prop="resultId"
        label="Result ID"
        width="260"
        show-overflow-tooltip
      />
      <el-table-column :label="t('asset.tableExport.rowCount')" width="130">
        <template #default="{ row }">{{ row.rowCount }}</template>
      </el-table-column>
      <el-table-column prop="sessionId" label="Session ID" width="260" show-overflow-tooltip />
      <el-table-column :label="t('asset.tableExport.columns.createdAt')" width="180">
        <template #default="{ row }">
          {{ formatDateTime(row.createTime) }}
        </template>
      </el-table-column>
      <el-table-column
        v-if="!legacy || userStore.userInfo?.superAdmin"
        :label="t('common.actions')"
        width="200"
        fixed="right"
      >
        <template #default="{ row }">
          <el-button
            v-if="!row.legacy || userStore.userInfo?.superAdmin"
            v-permission="'asset:export:download'"
            link
            type="success"
            @click="handleDownload(row)"
          >
            {{ t('common.download') }}
          </el-button>
          <el-button
            v-if="!row.legacy"
            v-permission="'asset:export:delete'"
            link
            type="danger"
            @click="handleDelete(row)"
          >
            {{ t('asset.tableExport.deleteFile') }}
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <div v-if="!loading && exports.length === 0" class="empty-tip">
      {{ t('asset.tableExport.empty') }}
    </div>

    <div v-if="total > 0" class="pagination-wrap">
      <el-pagination
        v-model:current-page="page"
        v-model:page-size="pageSize"
        :total="total"
        :page-sizes="[5, 10, 20, 50]"
        layout="total, sizes, prev, pager, next"
        @current-change="handlePageChange"
        @size-change="handleSizeChange"
      />
    </div>
  </div>
</template>
