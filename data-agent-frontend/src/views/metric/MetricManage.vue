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
  import { computed, onMounted, toRefs, ref } from 'vue';
  import { useI18n } from 'vue-i18n';
  import { ElMessage, ElMessageBox } from 'element-plus';
  import HelpTip from '@/components/common/HelpTip.vue';
  import { useDatasourceSelection } from '@/composables/useDatasourceSelection';
  import { usePagedList } from '@/composables/usePagedList';
  import {
    listMetrics,
    deleteMetric,
    metricCalculationTypeLabels,
    metricValueTypeLabels,
    type MetricInfo,
  } from '@/api/metric';
  import { formatDateTime } from '@/utils/dateTime';
  import MetricEditDialog from './components/MetricEditDialog.vue';
  import MetricDependenciesDrawer from './components/MetricDependenciesDrawer.vue';

  const { t } = useI18n();
  const keyword = ref('');

  const {
    list: datasourceList,
    loading: datasourceLoading,
    error: datasourceError,
    loadSelection: fetchDatasourceList,
    selectedDatasourceId,
  } = useDatasourceSelection();
  const datasourceEmpty = ref(false);

  const metricDialogVisible = ref(false);
  const selectedMetric = ref<MetricInfo | null>(null);
  const dependenciesVisible = ref(false);
  const dependencyMetric = ref<MetricInfo | null>(null);

  const filteredRows = computed(() => {
    const kw = keyword.value.trim().toLowerCase();
    if (!kw) {
      return metricRows.value;
    }
    return metricRows.value.filter(
      r =>
        (r.name || '').toLowerCase().includes(kw) ||
        (r.metricKey || '').toLowerCase().includes(kw) ||
        (r.aliases || '').toLowerCase().includes(kw),
    );
  });

  const {
    loading: metricLoading,
    error: metricError,
    rows: metricRows,
    page: pagination,
    loadPage: loadMetrics,
    handlePageChange,
    handleSizeChange,
  } = usePagedList<MetricInfo>(async pagination => {
    if (selectedDatasourceId.value === undefined) return { items: [], total: 0 };
    return listMetrics({ datasourceId: selectedDatasourceId.value, ...pagination });
  });
  const { page, pageSize, total } = toRefs(pagination);

  const handleDatasourceChange = () => {
    metricDialogVisible.value = false;
    dependenciesVisible.value = false;
    dependencyMetric.value = null;
    selectedMetric.value = null;
    keyword.value = '';
    page.value = 1;
    total.value = 0;
    void loadMetrics();
  };

  const handleOpenCreate = () => {
    selectedMetric.value = null;
    metricDialogVisible.value = true;
  };

  const handleOpenEdit = (row: MetricInfo) => {
    selectedMetric.value = row;
    metricDialogVisible.value = true;
  };

  const calculationTypeLabel = (row: MetricInfo) => {
    const key = metricCalculationTypeLabels[row.calculationType];
    return key ? t(key) : '-';
  };

  const valueTypeLabel = (row: MetricInfo) => {
    const key = row.valueType ? metricValueTypeLabels[row.valueType] : undefined;
    return key ? t(key) : t('metric.notConfigured');
  };

  const handleDelete = async (row: MetricInfo) => {
    const datasourceId = selectedDatasourceId.value;
    try {
      await ElMessageBox.confirm(t('metric.deleteConfirm', { name: row.name }), t('common.tip'), {
        type: 'warning',
        confirmButtonText: t('common.confirm'),
        cancelButtonText: t('common.cancel'),
      });
      await deleteMetric(row.id);
      ElMessage.success(t('metric.deleteSuccess'));
      if (datasourceId !== selectedDatasourceId.value) return;
      if (metricRows.value.length === 1 && page.value > 1) {
        page.value -= 1;
      }
      await loadMetrics();
    } catch {
      // ignore cancel
    }
  };

  const initialize = async () => {
    await fetchDatasourceList();
    if (datasourceList.value.length === 0) {
      datasourceEmpty.value = true;
      metricRows.value = [];
      total.value = 0;
      return;
    }
    datasourceEmpty.value = false;
    await loadMetrics();
  };

  onMounted(() => {
    void initialize();
  });
</script>

<template>
  <div class="metric-page">
    <div class="page-header">
      <h2 class="page-title page-title-with-help">
        {{ t('metric.title') }}
        <HelpTip>
          <strong>{{ t('metric.helpTitle') }}</strong>
          {{ t('metric.helpContent') }}
        </HelpTip>
      </h2>
    </div>

    <section>
      <div class="section-header">
        <div class="section-header-actions">
          <el-select
            v-model="selectedDatasourceId"
            class="datasource-field"
            filterable
            :placeholder="t('metric.selectDatasource')"
            :loading="datasourceLoading"
            :disabled="datasourceLoading"
            @change="handleDatasourceChange"
          >
            <el-option
              v-for="item in datasourceList"
              :key="item.id"
              :label="`${item.name} (${item.type})`"
              :value="item.id"
            />
          </el-select>
          <el-input
            v-model="keyword"
            class="keyword-field"
            clearable
            :placeholder="t('metric.keywordPlaceholder')"
          />
          <el-button
            v-permission="'semantic:metric:create'"
            v-if="!datasourceEmpty"
            type="primary"
            :disabled="selectedDatasourceId === undefined"
            @click="handleOpenCreate"
          >
            {{ t('metric.addMetric') }}
          </el-button>
          <el-tag v-if="!datasourceEmpty" type="primary" effect="plain">
            {{ t('metric.total', { total }) }}
          </el-tag>
        </div>
      </div>

      <div v-if="datasourceError" class="semantic-error-tip">
        {{ t('metric.datasourceLoadFailed', { message: datasourceError.message }) }}
      </div>
      <div v-else-if="datasourceEmpty" class="semantic-error-tip">
        {{ t('metric.noDatasource') }}
      </div>

      <template v-else>
        <el-table v-loading="metricLoading" :data="filteredRows" class="semantic-table">
          <el-table-column
            prop="metricKey"
            :label="t('metric.columns.metricKey')"
            min-width="160"
          />
          <el-table-column prop="name" :label="t('metric.columns.name')" min-width="160" />
          <el-table-column :label="t('metric.columns.definitionType')" width="110">
            <template #default="{ row }">
              {{
                row.definitionType === 'FORMULA'
                  ? t('metric.definitionType.FORMULA')
                  : t('metric.definitionType.SQL')
              }}
            </template>
          </el-table-column>
          <el-table-column
            prop="calculationType"
            :label="t('metric.columns.calculationType')"
            min-width="140"
          >
            <template #default="{ row }: { row: MetricInfo }">
              {{ calculationTypeLabel(row) }}
            </template>
          </el-table-column>
          <el-table-column prop="valueType" :label="t('metric.columns.valueType')" min-width="120">
            <template #default="{ row }: { row: MetricInfo }">
              {{ valueTypeLabel(row) }}
            </template>
          </el-table-column>
          <el-table-column prop="unit" :label="t('metric.columns.unit')" min-width="100">
            <template #default="{ row }">{{ row.unit || '-' }}</template>
          </el-table-column>
          <el-table-column
            prop="resultMultiplier"
            :label="t('metric.columns.resultMultiplier')"
            min-width="140"
            show-overflow-tooltip
          />
          <el-table-column
            prop="currencyCode"
            :label="t('metric.columns.currencyCode')"
            min-width="90"
          >
            <template #default="{ row }">{{ row.currencyCode || '-' }}</template>
          </el-table-column>
          <el-table-column
            prop="aliases"
            :label="t('metric.columns.aliases')"
            min-width="180"
            show-overflow-tooltip
          >
            <template #default="{ row }">
              {{ row.aliases || '-' }}
            </template>
          </el-table-column>
          <el-table-column
            prop="measureExpr"
            :label="t('metric.columns.measureExpr')"
            min-width="180"
            show-overflow-tooltip
          >
            <template #default="{ row }">
              {{ row.measureExpr || '-' }}
            </template>
          </el-table-column>
          <el-table-column
            prop="filters"
            :label="t('metric.columns.filters')"
            min-width="200"
            show-overflow-tooltip
          >
            <template #default="{ row }">
              {{ row.filters || '-' }}
            </template>
          </el-table-column>
          <el-table-column
            prop="timeField"
            :label="t('metric.columns.timeField')"
            min-width="140"
            show-overflow-tooltip
          >
            <template #default="{ row }">
              {{ row.timeField || '-' }}
            </template>
          </el-table-column>
          <el-table-column
            prop="description"
            :label="t('metric.columns.description')"
            min-width="220"
            show-overflow-tooltip
          >
            <template #default="{ row }">
              {{ row.description || '-' }}
            </template>
          </el-table-column>
          <el-table-column :label="t('common.updatedAt')" width="180">
            <template #default="{ row }">
              {{ formatDateTime(row.updateTime) }}
            </template>
          </el-table-column>
          <el-table-column :label="t('common.actions')" width="260" fixed="right">
            <template #default="{ row }">
              <el-button
                v-permission="'semantic:metric:read'"
                link
                type="primary"
                @click="
                  dependencyMetric = row;
                  dependenciesVisible = true;
                "
              >
                {{ t('metric.dependencies.title') }}
              </el-button>
              <el-button
                v-permission="'semantic:metric:update'"
                link
                type="primary"
                @click="handleOpenEdit(row)"
              >
                {{ t('common.edit') }}
              </el-button>
              <el-button
                v-permission="'semantic:metric:delete'"
                link
                type="danger"
                @click="handleDelete(row)"
              >
                {{ t('common.delete') }}
              </el-button>
            </template>
          </el-table-column>
        </el-table>

        <div v-if="total > 0" class="pagination-wrap">
          <el-pagination
            v-model:current-page="page"
            v-model:page-size="pageSize"
            :total="total"
            :page-sizes="[10, 20, 50]"
            layout="total, sizes, prev, pager, next"
            @current-change="handlePageChange"
            @size-change="handleSizeChange"
          />
        </div>

        <div v-if="metricError" class="semantic-error-tip">
          {{ t('metric.loadFailed', { error: metricError }) }}
        </div>
      </template>
    </section>

    <MetricEditDialog
      :key="selectedDatasourceId ?? 'none'"
      v-model="metricDialogVisible"
      :metric="selectedMetric"
      :datasource-id="selectedDatasourceId"
      @saved="loadMetrics"
    />
    <MetricDependenciesDrawer v-model="dependenciesVisible" :metric="dependencyMetric" />
  </div>
</template>

<style scoped>
  .metric-page {
    display: flex;
    flex-direction: column;
  }

  .keyword-field {
    width: 220px;
  }

  .datasource-field {
    width: 200px;
  }
</style>
