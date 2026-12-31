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
  import { ref, reactive, onMounted } from 'vue';
  import { useRouter } from 'vue-router';
  import { useI18n } from 'vue-i18n';
  import { ElMessage, ElMessageBox } from 'element-plus';
  import { useDatasource } from '@/composables/useDatasource';
  import {
    deleteDatasource,
    activateDatasource,
    deactivateDatasource,
    getDatasourceList,
    testDatasource,
    type DatasourceResponse,
  } from '@/api/datasource';
  import DatasourceEditDialog from './components/DatasourceEditDialog.vue';
  import CsvImportPanel from './components/CsvImportPanel.vue';
  import DatasourceTablesDrawer from './components/DatasourceTablesDrawer.vue';

  const router = useRouter();
  const { t } = useI18n();
  const { list: dataSourceList, loading, error, fetchList } = useDatasource(getDatasourceList);

  const dialogVisible = ref(false);
  const csvVisible = ref(false);
  const tablesVisible = ref(false);
  const selectedDatasource = ref<DatasourceResponse>();

  const handleViewTables = (row: DatasourceResponse) => {
    selectedDatasource.value = row;
    tablesVisible.value = true;
  };
  const editingDatasource = ref<DatasourceResponse>();
  onMounted(fetchList);
  const handleAdd = () => {
    editingDatasource.value = undefined;
    dialogVisible.value = true;
  };
  const handleEdit = (row: DatasourceResponse) => {
    editingDatasource.value = row;
    dialogVisible.value = true;
  };

  const handleDelete = async (row: DatasourceResponse) => {
    try {
      await ElMessageBox.confirm(
        t('datasource.deleteConfirm', { name: row.name }),
        t('common.tip'),
        {
          confirmButtonText: t('common.confirm'),
          cancelButtonText: t('common.cancel'),
          type: 'warning',
        },
      );
      await deleteDatasource(row.id);
      await fetchList();
      ElMessage.success(t('common.deleteSuccess'));
    } catch {
      // 用户取消或错误已由拦截器处理
    }
  };

  const testingIds = reactive(new Set<number>());

  const handleTestConnection = async (row: DatasourceResponse) => {
    if (testingIds.has(row.id)) return;

    testingIds.add(row.id);

    try {
      const result = await testDatasource(row.id);

      if (result.success) {
        ElMessage.success(t('datasource.test.success'));
      } else {
        ElMessage.error(t('datasource.test.failed'));
      }
    } catch {
      // 请求异常由现有 request 拦截器统一提示。
    } finally {
      testingIds.delete(row.id);
      await fetchList();
    }
  };

  const handleActivate = async (row: DatasourceResponse) => {
    try {
      await activateDatasource(row.id);
      await fetchList();
      ElMessage.success(t('datasource.activateSuccess'));
    } catch {
      // 错误已由 request 拦截器统一处理
    }
  };

  const handleDeactivate = async (row: DatasourceResponse) => {
    try {
      await deactivateDatasource(row.id);
      await fetchList();
      ElMessage.success(t('datasource.deactivateSuccess'));
    } catch {
      // 错误已由 request 拦截器统一处理
    }
  };
</script>

<template>
  <div>
    <div class="page-header">
      <h2 class="page-title">{{ t('datasource.title') }}</h2>
      <div>
        <el-button @click="csvVisible = true">{{ t('datasource.csvSpace') }}</el-button>
        <el-button
          v-permission="'data:jdbc-driver:read'"
          @click="router.push('/data-source/drivers')"
        >
          {{ t('datasource.driver.title') }}
        </el-button>
        <el-button v-permission="'data:datasource:create'" type="primary" @click="handleAdd">
          {{ t('datasource.addDatasource') }}
        </el-button>
      </div>
    </div>
    <el-table v-loading="loading" :data="dataSourceList" style="width: 100%">
      <el-table-column type="expand">
        <template #default="{ row }">
          <div class="expand-content">
            <div class="expand-item">
              <span class="expand-label">{{ t('datasource.expand.port') }}</span>
              <span>{{ row.port ?? '-' }}</span>
            </div>
            <div class="expand-item">
              <span class="expand-label">{{ t('datasource.expand.databaseName') }}</span>
              <span>{{ row.databaseName ?? '-' }}</span>
            </div>
            <div class="expand-item">
              <span class="expand-label">{{ t('datasource.expand.username') }}</span>
              <span>{{ row.username ?? '-' }}</span>
            </div>
            <div class="expand-item">
              <span class="expand-label">{{ t('datasource.expand.connectionUrl') }}</span>
              <span>{{ row.hasConnectionUrl ? t('datasource.expand.urlConfigured') : '-' }}</span>
            </div>
            <div class="expand-item">
              <span class="expand-label">{{ t('datasource.expand.description') }}</span>
              <span>{{ row.description || '-' }}</span>
            </div>
          </div>
        </template>
      </el-table-column>
      <el-table-column prop="name" :label="t('common.name')" />
      <el-table-column :label="t('common.type')">
        <template #default="{ row }">
          {{ row.sourceType === 'CSV' ? t('datasource.csvMysqlLabel') : row.type }}
        </template>
      </el-table-column>
      <el-table-column :label="t('datasource.driverColumn')" min-width="160">
        <template #default="{ row }">
          <el-tag v-if="row.driverValid === false" type="danger" size="small">
            {{ t('datasource.driver.invalid') }}
          </el-tag>
          <span v-else>{{ row.driverName || '-' }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="host" :label="t('datasource.host')" />
      <el-table-column prop="status" :label="t('datasource.statusColumn')">
        <template #default="{ row }">
          <el-tag :type="row.status === 'ACTIVE' ? 'success' : 'danger'">
            {{
              row.status === 'ACTIVE'
                ? t('datasource.status.active')
                : t('datasource.status.disabled')
            }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column :label="t('datasource.lastTestResult')" width="170">
        <template #default="{ row }">
          <el-tag v-if="row.testStatus === 'SUCCESS'" type="success">
            {{ t('common.success') }}
          </el-tag>
          <el-tag v-else-if="row.testStatus === 'FAILED'" type="danger">
            {{ t('common.failed') }}
          </el-tag>
          <span v-else>{{ t('datasource.test.untested') }}</span>
        </template>
      </el-table-column>
      <el-table-column :label="t('common.actions')" width="560">
        <template #default="{ row }">
          <el-button
            v-permission="'data:datasource:update'"
            link
            type="primary"
            :loading="testingIds.has(row.id)"
            :disabled="testingIds.has(row.id)"
            @click="handleTestConnection(row)"
          >
            {{ t('datasource.actions.testConnection') }}
          </el-button>
          <el-button
            v-permission="'data:datasource:update'"
            link
            type="primary"
            @click="handleViewTables(row)"
          >
            {{ t('datasource.actions.viewTables') }}
          </el-button>
          <el-button
            v-permission="'semantic:table:read'"
            link
            type="primary"
            @click="router.push({ path: '/semantic/table', query: { datasourceId: row.id } })"
          >
            {{ t('datasource.tableSemantics') }}
          </el-button>
          <el-button
            v-permission="'data:datasource:update'"
            v-if="row.sourceType !== 'CSV'"
            link
            type="primary"
            @click="handleEdit(row)"
          >
            {{ t('common.edit') }}
          </el-button>
          <el-button
            v-permission="'data:datasource:set-status'"
            v-if="row.status !== 'ACTIVE'"
            link
            type="success"
            @click="handleActivate(row)"
          >
            {{ t('datasource.actions.activate') }}
          </el-button>
          <el-button
            v-permission="'data:datasource:set-status'"
            v-else
            link
            type="warning"
            @click="handleDeactivate(row)"
          >
            {{ t('datasource.actions.deactivate') }}
          </el-button>
          <el-button
            v-permission="'data:datasource:delete'"
            v-if="row.sourceType !== 'CSV'"
            link
            type="danger"
            @click="handleDelete(row)"
          >
            {{ t('common.delete') }}
          </el-button>
        </template>
      </el-table-column>
    </el-table>
    <div v-if="error" class="error-tip">
      {{ t('datasource.loadFailed') }}
      <el-button type="primary" link @click="fetchList">{{ t('datasource.clickRetry') }}</el-button>
    </div>
  </div>

  <CsvImportPanel v-model="csvVisible" />

  <DatasourceTablesDrawer
    v-if="tablesVisible && selectedDatasource"
    :key="selectedDatasource.id"
    v-model="tablesVisible"
    :datasource-id="selectedDatasource.id"
    :datasource-name="selectedDatasource.name"
  />

  <DatasourceEditDialog
    v-if="dialogVisible"
    v-model="dialogVisible"
    :datasource="editingDatasource"
    @saved="fetchList"
  />
</template>

<style scoped>
  .error-tip {
    text-align: center;
    padding: 16px 0;
    color: var(--app-accent);
    font-size: 14px;
  }

  .expand-content {
    padding: 12px 48px;
    display: grid;
    grid-template-columns: repeat(2, 1fr);
    gap: 8px 32px;
    font-size: 14px;
    color: var(--app-text-secondary);
  }

  .expand-item {
    display: flex;
    gap: 4px;
  }

  .expand-label {
    color: var(--app-text-muted);
    white-space: nowrap;
  }
</style>
