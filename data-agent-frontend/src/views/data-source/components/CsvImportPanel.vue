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
  import { computed, onBeforeUnmount, reactive, ref, toRefs, watch } from 'vue';
  import { usePagedList } from '@/composables/usePagedList';
  import { useRouter } from 'vue-router';
  import { useI18n } from 'vue-i18n';
  import { ElMessage, ElMessageBox } from 'element-plus';
  import { useUserStore } from '@/stores/user';
  import {
    deleteCsv,
    getCsvImports,
    syncCsv,
    type CsvImport,
    type CsvImportStatus,
  } from '@/api/csvImport';
  import CsvUploadDialog from './CsvUploadDialog.vue';

  const visible = defineModel<boolean>({ required: true });
  const user = useUserStore();
  const router = useRouter();
  const { t } = useI18n();
  const uploadVisible = ref(false);
  const initial = ref<CsvImport>();
  // Each row owns its operation, including the pending delete confirmation.
  const operating = reactive(new Set<string>());
  let timer: ReturnType<typeof setTimeout> | undefined;
  const pollingStatuses = new Set<CsvImportStatus>([
    'QUEUED',
    'IMPORTING',
    'DATA_READY',
    'SYNCING',
    'CLEANING',
    'CLEANUP_FAILED',
    'DELETING',
  ]);
  const deletableStatuses = new Set<CsvImportStatus>([
    'PREVIEWED',
    'READY',
    'IMPORT_FAILED',
    'SYNC_FAILED',
    'CLEANUP_FAILED',
    'DELETE_FAILED',
    'EXPIRED',
  ]);
  const statusLabels = computed<Record<CsvImportStatus, string>>(() => ({
    PREVIEWED: t('datasource.csv.status.PREVIEWED'),
    QUEUED: t('datasource.csv.status.QUEUED'),
    IMPORTING: t('datasource.csv.status.IMPORTING'),
    DATA_READY: t('datasource.csv.status.DATA_READY'),
    SYNCING: t('datasource.csv.status.SYNCING'),
    CLEANING: t('datasource.csv.status.CLEANING'),
    CLEANUP_FAILED: t('datasource.csv.status.CLEANUP_FAILED'),
    READY: t('datasource.csv.status.READY'),
    IMPORT_FAILED: t('datasource.csv.status.IMPORT_FAILED'),
    SYNC_FAILED: t('datasource.csv.status.SYNC_FAILED'),
    DELETING: t('datasource.csv.status.DELETING'),
    DELETE_FAILED: t('datasource.csv.status.DELETE_FAILED'),
    EXPIRED: t('datasource.csv.status.EXPIRED'),
  }));

  function statusLabel(status: CsvImportStatus): string {
    return statusLabels.value[status] ?? status;
  }

  function stopPolling() {
    clearTimeout(timer);
  }

  const {
    rows,
    page: pagination,
    loading,
    loadPage,
    invalidate,
  } = usePagedList<CsvImport>(({ page, pageSize }) => getCsvImports(page, pageSize), {
    preserveRows: true,
    onLoaded: result => {
      if (visible.value && result.items.some(row => pollingStatuses.has(row.status))) {
        timer = setTimeout(load, 3000);
      }
    },
  });
  const { page, total } = toRefs(pagination);

  async function load() {
    stopPolling();
    if (visible.value) await loadPage();
  }

  watch(visible, open => {
    if (open) {
      page.value = 1;
      load();
    } else {
      invalidate();
      stopPolling();
    }
  });
  onBeforeUnmount(() => {
    invalidate();
    stopPolling();
  });

  function upload(row?: CsvImport) {
    if (row && operating.has(row.id)) return;
    initial.value = row;
    uploadVisible.value = true;
  }

  async function retry(row: CsvImport) {
    if (operating.has(row.id)) return;
    operating.add(row.id);
    try {
      await syncCsv(row.id);
      await load();
    } catch {
      /* The request interceptor displays the error. */
    } finally {
      operating.delete(row.id);
    }
  }

  async function remove(row: CsvImport) {
    if (operating.has(row.id)) return;
    operating.add(row.id);
    try {
      await ElMessageBox.confirm(
        t('datasource.csv.deleteConfirm', { name: row.displayName }),
        t('datasource.csv.deleteTitle'),
        {
          confirmButtonText: t('common.confirm'),
          cancelButtonText: t('common.cancel'),
          type: 'warning',
        },
      );
      await deleteCsv(row.id);
      ElMessage.success(t('datasource.csv.deleted'));
      if (rows.value.length === 1 && page.value > 1) page.value--;
      await load();
    } catch {
      // Ignore dialog cancellation; request failures are displayed by the interceptor.
    } finally {
      operating.delete(row.id);
    }
  }

  function semantic(datasourceId?: number) {
    visible.value = false;
    router.push({ path: '/semantic/table', query: { datasourceId } });
  }
</script>

<template>
  <el-drawer v-model="visible" :title="t('datasource.csvSpace')" size="min(1200px, 95vw)">
    <el-alert :title="t('datasource.csv.alert')" type="info" :closable="false" />
    <div class="csv-actions">
      <el-button v-permission="'data:csv:import'" type="primary" @click="upload()">
        {{ t('datasource.csv.import') }}
      </el-button>
      <el-button :loading="loading" @click="load">{{ t('common.refresh') }}</el-button>
      <el-button v-permission="'semantic:table:read'" @click="semantic()">
        {{ t('datasource.csv.manageSemantics') }}
      </el-button>
    </div>
    <el-table v-loading="loading" :data="rows">
      <el-table-column
        prop="displayName"
        :label="t('datasource.csv.columns.displayName')"
        min-width="150"
        show-overflow-tooltip
      />
      <el-table-column
        prop="originalFilename"
        :label="t('datasource.csv.columns.originalFilename')"
        min-width="150"
        show-overflow-tooltip
      />
      <el-table-column :label="t('common.status')" width="130">
        <template #default="{ row }">
          <el-tag
            :type="
              row.status === 'READY' ? 'success' : row.status.includes('FAILED') ? 'danger' : 'info'
            "
          >
            {{ statusLabel(row.status) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column :label="t('datasource.csv.columns.records')" width="110">
        <template #default="{ row }">
          {{ row.status === 'READY' ? row.rowCount : row.processedRows }}
        </template>
      </el-table-column>
      <el-table-column
        prop="errorMessage"
        :label="t('datasource.csv.columns.errorMessage')"
        min-width="200"
        show-overflow-tooltip
      />
      <el-table-column :label="t('common.actions')" width="190">
        <template #default="{ row }">
          <el-button
            v-if="row.status === 'READY'"
            v-permission="'semantic:table:read'"
            link
            type="primary"
            @click="semantic(row.datasourceId)"
          >
            {{ t('datasource.tableSemantics') }}
          </el-button>
          <el-button
            v-if="['PREVIEWED', 'IMPORT_FAILED'].includes(row.status)"
            v-permission="'data:csv:import'"
            link
            type="primary"
            :disabled="operating.has(row.id)"
            @click="upload(row)"
          >
            {{ t('datasource.csv.adjustAndImport') }}
          </el-button>
          <el-button
            v-if="
              row.status === 'SYNC_FAILED' &&
              user.hasPermission('data:csv:import') &&
              user.hasPermission('semantic:table:sync')
            "
            link
            type="primary"
            :loading="operating.has(row.id)"
            @click="retry(row)"
          >
            {{ t('datasource.csv.retrySync') }}
          </el-button>
          <el-button
            v-if="deletableStatuses.has(row.status)"
            v-permission="'data:csv:delete'"
            link
            type="danger"
            :disabled="operating.has(row.id)"
            @click="remove(row)"
          >
            {{ t('common.delete') }}
          </el-button>
        </template>
      </el-table-column>
    </el-table>
    <el-pagination
      v-model:current-page="page"
      :page-size="10"
      :total="total"
      layout="prev, pager, next, total"
      class="csv-pagination"
      @current-change="load"
    />
    <CsvUploadDialog v-model="uploadVisible" :initial="initial" @imported="load" />
  </el-drawer>
</template>

<style scoped>
  .csv-actions {
    display: flex;
    gap: 8px;
    margin: 18px 0;
  }
  .csv-pagination {
    margin-top: 18px;
    justify-content: flex-end;
  }
</style>
