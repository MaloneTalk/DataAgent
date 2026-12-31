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
  import { onMounted, ref } from 'vue';
  import { useI18n } from 'vue-i18n';
  import { getDatasourcePhysicalTables, type DatasourceTable } from '@/api/datasource';

  const visible = defineModel<boolean>({ required: true });
  const { t } = useI18n();

  const props = defineProps<{
    datasourceId: number;
    datasourceName: string;
  }>();

  const tables = ref<DatasourceTable[]>([]);
  const loading = ref(false);
  const failed = ref(false);

  const loadTables = async () => {
    if (loading.value) return;

    loading.value = true;
    failed.value = false;
    tables.value = [];

    try {
      tables.value = await getDatasourcePhysicalTables(props.datasourceId);
    } catch {
      failed.value = true;
      // 请求错误由现有 request 拦截器统一提示。
    } finally {
      loading.value = false;
    }
  };

  onMounted(() => {
    void loadTables();
  });
</script>

<template>
  <el-drawer
    v-model="visible"
    :title="t('datasource.tables.title', { name: datasourceName })"
    size="min(720px, 100%)"
  >
    <div v-loading="loading" class="tables-content">
      <template v-if="failed">
        <el-alert
          :title="t('datasource.tables.loadFailed')"
          type="error"
          :closable="false"
          show-icon
        />
        <el-button class="retry-button" @click="loadTables">
          {{ t('datasource.tables.reload') }}
        </el-button>
      </template>

      <template v-else-if="!loading">
        <p class="table-count">{{ t('datasource.tables.count', { count: tables.length }) }}</p>

        <el-table :data="tables" :empty-text="t('datasource.tables.empty')">
          <el-table-column
            prop="tableName"
            :label="t('common.name')"
            min-width="180"
            show-overflow-tooltip
          />

          <el-table-column :label="t('common.type')" width="110">
            <template #default="{ row }">
              <el-tag :type="row.objectType === 'VIEW' ? 'warning' : 'info'">
                {{
                  row.objectType === 'VIEW'
                    ? t('datasource.tables.view')
                    : row.objectType === 'TABLE'
                      ? t('datasource.tables.table')
                      : row.objectType
                }}
              </el-tag>
            </template>
          </el-table-column>

          <el-table-column :label="t('common.remark')" min-width="180" show-overflow-tooltip>
            <template #default="{ row }">
              {{ row.remarks || '-' }}
            </template>
          </el-table-column>
        </el-table>
      </template>
    </div>
  </el-drawer>
</template>

<style scoped>
  .tables-content {
    min-height: 160px;
  }

  .table-count {
    margin: 0 0 16px;
    color: var(--app-text-secondary);
  }

  .retry-button {
    margin-top: 16px;
  }
</style>
