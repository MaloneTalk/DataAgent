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
  import { computed, onMounted, ref, watch } from 'vue';
  import { useRoute, useRouter } from 'vue-router';
  import { useI18n } from 'vue-i18n';
  import { ElMessage, ElMessageBox } from 'element-plus';
  import HelpTip from '@/components/common/HelpTip.vue';
  import { useDatasourceSelection } from '@/composables/useDatasourceSelection';
  import { formatDateTime } from '@/utils/dateTime';
  import {
    getTableSemanticPage,
    refreshPhysicalStatus,
    resetTableSemantic,
    type TableSemanticInfo,
  } from '@/api/semantic';
  import { usePagedList } from '@/composables/usePagedList';
  import TableSemanticEditDialog from './TableSemanticEditDialog.vue';
  import ColumnSemanticManage from './ColumnSemanticManage.vue';
  import SyncPhysicalTableDialog from './SyncPhysicalTableDialog.vue';
  import { buildSyncSummary, physicalStatusSyncSummaryFields } from '../utils';

  const { t } = useI18n();
  const route = useRoute();
  const router = useRouter();
  const {
    list: datasourceList,
    loading: datasourceLoading,
    error: datasourceError,
    loadSelection,
    selectedDatasourceId,
  } = useDatasourceSelection();
  const datasourceId = computed({
    get: () => selectedDatasourceId.value ?? null,
    set: (value: number | null) => {
      selectedDatasourceId.value = value ?? undefined;
    },
  });
  const editingTable = ref<TableSemanticInfo | null>(null);

  const columnDrawerVisible = ref(false);
  const selectedTableForColumns = ref('');
  const columnManageRef = ref<InstanceType<typeof ColumnSemanticManage>>();

  const syncDialogVisible = ref(false);
  const refreshingPhysicalStatus = ref(false);

  const { loading, error, rows, page, loadPage, handlePageChange, handleSizeChange } =
    usePagedList<TableSemanticInfo>(async pagination => {
      if (datasourceId.value === null) return { items: [], total: 0 };
      return getTableSemanticPage({ datasourceId: datasourceId.value, ...pagination });
    });

  const handleDatasourceChange = async () => {
    editingTable.value = null;
    columnDrawerVisible.value = false;
    selectedTableForColumns.value = '';
    syncDialogVisible.value = false;
    page.page = 1;
    page.total = 0;
    if (datasourceId.value !== null && route.query.datasourceId !== String(datasourceId.value)) {
      void router.replace({ query: { ...route.query, datasourceId: datasourceId.value } });
    }
    await loadPage();
  };

  watch(
    () => route.query.datasourceId,
    value => {
      const datasource = datasourceList.value.find(item => String(item.id) === value);
      if (!datasource || datasource.id === datasourceId.value) return;
      datasourceId.value = datasource.id;
      void handleDatasourceChange();
    },
  );

  const handleReset = async (row: TableSemanticInfo) => {
    const selectedDatasourceId = datasourceId.value;
    if (selectedDatasourceId === null) return;
    try {
      await ElMessageBox.confirm(
        t('semantic.table.resetConfirm', { tableName: row.tableName }),
        t('semantic.table.resetConfirmTitle'),
        {
          confirmButtonText: t('common.confirm'),
          cancelButtonText: t('common.cancel'),
          type: 'warning',
        },
      );
      await resetTableSemantic(selectedDatasourceId, row.tableName);
      ElMessage.success(t('semantic.table.resetSuccess'));
      await loadPage();
    } catch (err) {
      if (err !== 'cancel') {
        ElMessage.error((err as Error).message);
      }
    }
  };

  const handleManageColumns = (row: TableSemanticInfo) => {
    if (datasourceId.value === null) return;
    selectedTableForColumns.value = row.tableName;
    columnDrawerVisible.value = true;
  };

  const handleColumnsDrawerOpened = () => {
    void columnManageRef.value?.handleTableChange(selectedTableForColumns.value);
  };

  const handleOpenSync = () => {
    if (datasourceId.value === null) return;
    syncDialogVisible.value = true;
  };

  const handleRefreshPhysicalStatus = async () => {
    const selectedDatasourceId = datasourceId.value;
    if (selectedDatasourceId === null) return;
    refreshingPhysicalStatus.value = true;
    try {
      const result = await refreshPhysicalStatus(selectedDatasourceId);
      ElMessage.success(buildSyncSummary(result, physicalStatusSyncSummaryFields));
      await loadPage();
      if (columnDrawerVisible.value && selectedTableForColumns.value && columnManageRef.value) {
        await columnManageRef.value.handleTableChange(selectedTableForColumns.value);
      }
    } catch (err) {
      ElMessage.error((err as Error).message);
    } finally {
      refreshingPhysicalStatus.value = false;
    }
  };

  const handleSyncCompleted = async (selectedTableNames: string[]) => {
    await loadPage();
    const normalizedSelectedTableNameSet = new Set(
      selectedTableNames.map(tableName => tableName.trim().toLowerCase()),
    );
    if (
      columnDrawerVisible.value &&
      selectedTableForColumns.value &&
      normalizedSelectedTableNameSet.has(selectedTableForColumns.value.trim().toLowerCase()) &&
      columnManageRef.value
    ) {
      await columnManageRef.value.handleTableChange(selectedTableForColumns.value);
    }
  };

  onMounted(async () => {
    await loadSelection(Number(route.query.datasourceId) || undefined);
    await loadPage();
  });
</script>

<template>
  <section class="table-panel">
    <div class="page-header">
      <h2 class="page-title page-title-with-help">
        {{ t('semantic.table.title') }}
        <HelpTip>
          <strong>{{ t('semantic.table.helpTitle') }}</strong>
          {{ t('semantic.table.helpContent') }}
        </HelpTip>
      </h2>
    </div>

    <div class="section-header">
      <div class="section-header-actions">
        <el-select
          v-model="datasourceId"
          class="datasource-field"
          filterable
          :placeholder="t('semantic.table.selectDatasource')"
          :loading="datasourceLoading"
          :disabled="datasourceLoading || refreshingPhysicalStatus"
          @change="handleDatasourceChange"
        >
          <el-option
            v-for="item in datasourceList"
            :key="item.id"
            :label="`${item.name} (${item.type})`"
            :value="item.id"
          />
        </el-select>
        <el-tag type="primary" effect="plain">
          {{ t('semantic.table.total', { total: page.total }) }}
        </el-tag>
        <el-button
          v-permission="'semantic:table:sync'"
          :loading="refreshingPhysicalStatus"
          :disabled="datasourceId === null"
          @click="handleRefreshPhysicalStatus"
        >
          {{ t('semantic.table.refreshPhysicalStatus') }}
        </el-button>
        <el-button
          v-permission="'semantic:table:sync'"
          type="primary"
          :disabled="datasourceId === null || refreshingPhysicalStatus"
          @click="handleOpenSync"
        >
          {{ t('semantic.table.sync') }}
        </el-button>
      </div>
    </div>

    <div v-if="datasourceError || error" class="error-banner">
      <el-alert type="error" :closable="false" show-icon>
        {{
          datasourceError
            ? t('semantic.table.datasourceLoadFailed', { error: datasourceError.message })
            : error
        }}
      </el-alert>
    </div>

    <el-table
      v-loading="datasourceLoading || loading"
      :data="rows"
      :empty-text="
        datasourceId === null ? t('semantic.table.emptyNoDatasource') : t('semantic.table.empty')
      "
    >
      <el-table-column prop="tableName" :label="t('semantic.table.objectName')" min-width="150" />
      <el-table-column :label="t('common.type')" width="100" align="center">
        <template #default="{ row }">
          <el-tag :type="row.objectType === 'VIEW' ? 'warning' : 'info'" size="small">
            {{ row.objectType === 'VIEW' ? t('semantic.table.view') : t('semantic.table.table') }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="domain" :label="t('semantic.table.domain')" min-width="120" />
      <el-table-column
        :label="t('semantic.table.semanticDescription')"
        min-width="180"
        show-overflow-tooltip
      >
        <template #default="{ row }">
          {{ row.tableDescription || '-' }}
        </template>
      </el-table-column>
      <el-table-column
        :label="t('semantic.table.dataGranularity')"
        min-width="180"
        show-overflow-tooltip
      >
        <template #default="{ row }">
          {{ row.dataGranularity || '-' }}
        </template>
      </el-table-column>
      <el-table-column
        :label="t('semantic.table.businessKey')"
        min-width="180"
        show-overflow-tooltip
      >
        <template #default="{ row }">
          <el-tooltip v-if="row.businessKeyInvalidReason" :content="row.businessKeyInvalidReason">
            <el-text type="warning">
              {{
                t('semantic.table.businessKeyInvalid', {
                  columns: row.businessKeyColumns?.join(' + '),
                })
              }}
            </el-text>
          </el-tooltip>
          <span v-else>{{ row.businessKeyColumns?.join(' + ') || '-' }}</span>
        </template>
      </el-table-column>
      <el-table-column
        prop="isVisible"
        :label="t('semantic.table.visibility')"
        width="100"
        align="center"
      >
        <template #default="{ row }">
          <el-tag :type="row.isVisible ? 'success' : 'info'" size="small">
            {{ row.isVisible ? t('semantic.table.visible') : t('semantic.table.hidden') }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column :label="t('semantic.table.physicalStatus')" width="120" align="center">
        <template #default="{ row }">
          <el-tag :type="row.hasPhysicalTable ? 'success' : 'warning'" size="small">
            {{ row.hasPhysicalTable ? t('semantic.table.present') : t('semantic.table.missing') }}
          </el-tag>
        </template>
      </el-table-column>

      <el-table-column :label="t('common.updatedAt')" width="180">
        <template #default="{ row }">
          {{ formatDateTime(row.updateTime) }}
        </template>
      </el-table-column>
      <el-table-column :label="t('common.actions')" width="220" fixed="right">
        <template #default="{ row }">
          <el-button
            v-permission="'semantic:table:update'"
            link
            type="primary"
            size="small"
            @click="editingTable = row"
          >
            {{ t('common.edit') }}
          </el-button>
          <el-button
            v-permission="'semantic:column:read'"
            link
            type="primary"
            size="small"
            @click="handleManageColumns(row)"
          >
            {{ t('semantic.table.manageColumns') }}
          </el-button>
          <el-button
            v-permission="'semantic:table:update'"
            v-if="row.id !== null"
            link
            type="warning"
            size="small"
            @click="handleReset(row)"
          >
            {{ t('common.reset') }}
          </el-button>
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

    <TableSemanticEditDialog
      v-if="editingTable && datasourceId !== null"
      :table="editingTable"
      :datasource-id="datasourceId"
      @close="editingTable = null"
      @saved="loadPage"
    />

    <el-drawer
      v-model="columnDrawerVisible"
      :title="t('semantic.table.columnsDrawerTitle', { tableName: selectedTableForColumns })"
      direction="rtl"
      size="90%"
      @opened="handleColumnsDrawerOpened"
    >
      <ColumnSemanticManage
        v-if="columnDrawerVisible"
        ref="columnManageRef"
        :datasource-id="datasourceId"
      />
    </el-drawer>

    <SyncPhysicalTableDialog
      :key="datasourceId ?? 0"
      v-model="syncDialogVisible"
      :datasource-id="datasourceId"
      @synced="handleSyncCompleted"
    />
  </section>
</template>

<style scoped>
  .datasource-field {
    width: 240px;
  }

  .error-banner {
    margin-bottom: 16px;
  }

  .pagination-wrap {
    margin-top: 20px;
  }
</style>
