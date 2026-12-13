<!--
 * Copyright (C) 2026 github.com/MaloneTalk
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
      await ElMessageBox.confirm(`确定要删除数据源: ${row.name} 吗？`, '提示', {
        confirmButtonText: '确定',
        cancelButtonText: '取消',
        type: 'warning',
      });
      await deleteDatasource(row.id);
      await fetchList();
      ElMessage.success('删除成功');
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
        ElMessage.success(result.message);
      } else {
        ElMessage.error(result.message);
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
      ElMessage.success('激活成功');
    } catch {
      // 错误已由 request 拦截器统一处理
    }
  };

  const handleDeactivate = async (row: DatasourceResponse) => {
    try {
      await deactivateDatasource(row.id);
      await fetchList();
      ElMessage.success('禁用成功');
    } catch {
      // 错误已由 request 拦截器统一处理
    }
  };
</script>

<template>
  <div>
    <div class="page-header">
      <h2 class="page-title">数据源管理</h2>
      <div>
        <el-button @click="csvVisible = true">CSV 分析空间</el-button>
        <el-button v-permission="'data:datasource:create'" type="primary" @click="handleAdd">
          新增数据源
        </el-button>
      </div>
    </div>
    <el-table v-loading="loading" :data="dataSourceList" style="width: 100%">
      <el-table-column type="expand">
        <template #default="{ row }">
          <div class="expand-content">
            <div class="expand-item">
              <span class="expand-label">端口：</span>
              <span>{{ row.port ?? '-' }}</span>
            </div>
            <div class="expand-item">
              <span class="expand-label">数据库名：</span>
              <span>{{ row.databaseName ?? '-' }}</span>
            </div>
            <div class="expand-item">
              <span class="expand-label">用户名：</span>
              <span>{{ row.username ?? '-' }}</span>
            </div>
            <div class="expand-item">
              <span class="expand-label">连接URL：</span>
              <span>{{ row.connectionUrl || '-' }}</span>
            </div>
            <div class="expand-item">
              <span class="expand-label">描述：</span>
              <span>{{ row.description || '-' }}</span>
            </div>
          </div>
        </template>
      </el-table-column>
      <el-table-column prop="name" label="名称" />
      <el-table-column label="类型">
        <template #default="{ row }">
          {{ row.sourceType === 'CSV' ? 'CSV（MySQL）' : row.type }}
        </template>
      </el-table-column>
      <el-table-column prop="host" label="主机地址" />
      <el-table-column prop="status" label="激活状态">
        <template #default="{ row }">
          <el-tag :type="row.status === 'ACTIVE' ? 'success' : 'danger'">
            {{ row.status === 'ACTIVE' ? '已激活' : '已禁用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="最近测试结果" width="130">
        <template #default="{ row }">
          <el-tag v-if="row.testStatus === 'SUCCESS'" type="success">成功</el-tag>
          <el-tag v-else-if="row.testStatus === 'FAILED'" type="danger">失败</el-tag>
          <span v-else>未测试</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="500">
        <template #default="{ row }">
          <el-button
            v-permission="'data:datasource:update'"
            link
            type="primary"
            :loading="testingIds.has(row.id)"
            :disabled="testingIds.has(row.id)"
            @click="handleTestConnection(row)"
          >
            测试连接
          </el-button>
          <el-button
            v-permission="'data:datasource:update'"
            link
            type="primary"
            @click="handleViewTables(row)"
          >
            查看表
          </el-button>
          <el-button
            v-permission="'semantic:table:read'"
            link
            type="primary"
            @click="router.push({ path: '/semantic/table', query: { datasourceId: row.id } })"
          >
            表语义
          </el-button>
          <el-button
            v-permission="'data:datasource:update'"
            v-if="row.sourceType !== 'CSV'"
            link
            type="primary"
            @click="handleEdit(row)"
          >
            编辑
          </el-button>
          <el-button
            v-permission="'data:datasource:set-status'"
            v-if="row.status !== 'ACTIVE'"
            link
            type="success"
            @click="handleActivate(row)"
          >
            激活
          </el-button>
          <el-button
            v-permission="'data:datasource:set-status'"
            v-else
            link
            type="warning"
            @click="handleDeactivate(row)"
          >
            禁用
          </el-button>
          <el-button
            v-permission="'data:datasource:delete'"
            v-if="row.sourceType !== 'CSV'"
            link
            type="danger"
            @click="handleDelete(row)"
          >
            删除
          </el-button>
        </template>
      </el-table-column>
    </el-table>
    <div v-if="error" class="error-tip">
      数据加载失败，
      <el-button type="primary" link @click="fetchList">点击重试</el-button>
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
