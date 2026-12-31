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
  import { computed, reactive, ref, watch } from 'vue';
  import { useI18n } from 'vue-i18n';
  import type { FormInstance, FormRules } from 'element-plus';
  import { ElMessage, ElMessageBox } from 'element-plus';
  import { useFieldErrors } from '@/composables/useFieldErrors';
  import {
    getColumnSemanticPage,
    resetColumnSemantic,
    updateColumnSemantic,
    type ColumnSemanticInfo,
    type ColumnSemanticType,
  } from '@/api/semantic';
  import { usePagedList } from '@/composables/usePagedList';
  import { formatDateTime } from '@/utils/dateTime';

  const { t } = useI18n();

  interface ColumnEditForm {
    tableName: string;
    columnName: string;
    columnDescription: string;
    semanticType: ColumnSemanticType | '';
    isVisible: boolean;
  }

  const semanticTypeOptions = computed<Array<{ value: ColumnSemanticType; label: string }>>(() => [
    { value: 'IDENTIFIER', label: t('semantic.column.types.IDENTIFIER') },
    { value: 'DIMENSION', label: t('semantic.column.types.DIMENSION') },
    { value: 'MEASURE', label: t('semantic.column.types.MEASURE') },
    { value: 'TIME', label: t('semantic.column.types.TIME') },
    { value: 'LOCATION', label: t('semantic.column.types.LOCATION') },
  ]);

  const semanticTypeLabel = (value: ColumnSemanticType | null) =>
    semanticTypeOptions.value.find(option => option.value === value)?.label ?? '-';

  const props = defineProps<{
    datasourceId: number | null;
  }>();

  const selectedTableName = ref('');
  const dialogVisible = ref(false);
  const submitLoading = ref(false);
  const formRef = ref<FormInstance>();
  const form = reactive<ColumnEditForm>({
    tableName: '',
    columnName: '',
    columnDescription: '',
    semanticType: '',
    isVisible: true,
  });
  const { fieldErrors, clearFieldErrors, applyFieldErrors } = useFieldErrors(form);
  const rules = computed<FormRules<ColumnEditForm>>(() => ({
    tableName: [
      { required: true, message: t('semantic.column.tableNameRequired'), trigger: 'blur' },
    ],
    columnName: [
      { required: true, message: t('semantic.column.columnNameRequired'), trigger: 'blur' },
    ],
  }));

  const { loading, error, rows, page, loadPage, handlePageChange, handleSizeChange } =
    usePagedList<ColumnSemanticInfo>(async pagination => {
      if (!selectedTableName.value) return { items: [], total: 0 };
      if (props.datasourceId === null) throw new Error(t('semantic.column.selectDatasource'));
      return getColumnSemanticPage(selectedTableName.value, {
        datasourceId: props.datasourceId,
        ...pagination,
        sortOrder: 'asc',
      });
    });

  const handleTableChange = async (tableName: string) => {
    dialogVisible.value = false;
    selectedTableName.value = tableName;
    page.page = 1;
    await loadPage();
  };

  watch(
    () => props.datasourceId,
    () => handleTableChange(selectedTableName.value),
  );

  const handleOpenEdit = (row: ColumnSemanticInfo) => {
    clearFieldErrors();
    Object.assign(form, {
      tableName: selectedTableName.value,
      columnName: row.columnName,
      columnDescription: row.columnDescription ?? '',
      semanticType: row.semanticType ?? '',
      isVisible: row.isVisible,
    });
    dialogVisible.value = true;
  };

  const handleSubmit = async () => {
    if (!formRef.value) return;
    clearFieldErrors();
    const valid = await formRef.value.validate().catch(() => false);
    if (!valid) return;
    if (props.datasourceId === null) return;
    submitLoading.value = true;
    try {
      await updateColumnSemantic(form.tableName, {
        datasourceId: props.datasourceId,
        columnName: form.columnName,
        columnDescription: form.columnDescription.trim() || undefined,
        semanticType: form.semanticType || undefined,
        isVisible: form.isVisible,
      });
      ElMessage.success(t('common.updateSuccess'));
      dialogVisible.value = false;
      await loadPage();
    } catch (err) {
      applyFieldErrors(err);
    } finally {
      submitLoading.value = false;
    }
  };

  const handleReset = async (row: ColumnSemanticInfo) => {
    try {
      await ElMessageBox.confirm(
        t('semantic.column.resetConfirm', { columnName: row.columnName }),
        t('semantic.column.resetConfirmTitle'),
        {
          confirmButtonText: t('common.confirm'),
          cancelButtonText: t('common.cancel'),
          type: 'warning',
        },
      );
      if (props.datasourceId === null) return;
      await resetColumnSemantic(props.datasourceId, selectedTableName.value, row.columnName);
      ElMessage.success(t('semantic.column.resetSuccess'));
      await loadPage();
    } catch (err) {
      if (err !== 'cancel') {
        ElMessage.error((err as Error).message);
      }
    }
  };

  defineExpose({
    handleTableChange,
  });
</script>

<template>
  <section class="table-panel">
    <div class="section-header">
      <div>
        <h3>{{ t('semantic.column.title') }}</h3>
      </div>
      <el-tag type="primary" effect="plain">
        {{ t('semantic.column.total', { total: page.total }) }}
      </el-tag>
    </div>

    <div v-if="error" class="error-banner">
      <el-alert type="error" :closable="false" show-icon>{{ error }}</el-alert>
    </div>

    <el-table v-loading="loading" :data="rows">
      <el-table-column prop="columnName" :label="t('semantic.column.columnName')" min-width="150" />
      <el-table-column :label="t('semantic.column.physicalType')" width="120">
        <template #default="{ row }">
          {{ row.typeName || '-' }}
        </template>
      </el-table-column>
      <el-table-column :label="t('semantic.column.semanticType')" width="110" align="center">
        <template #default="{ row }">
          <el-tag v-if="row.semanticType" type="primary" size="small">
            {{ semanticTypeLabel(row.semanticType) }}
          </el-tag>
          <span v-else>-</span>
        </template>
      </el-table-column>
      <el-table-column
        prop="primaryKey"
        :label="t('semantic.column.primaryKey')"
        width="80"
        align="center"
      >
        <template #default="{ row }">
          <el-tag v-if="row.primaryKey" type="danger" size="small">PK</el-tag>
        </template>
      </el-table-column>
      <el-table-column :label="t('semantic.column.index')" min-width="180" show-overflow-tooltip>
        <template #default="{ row }">
          {{ row.indexInfo || '-' }}
        </template>
      </el-table-column>
      <el-table-column
        :label="t('semantic.column.semanticDescription')"
        min-width="180"
        show-overflow-tooltip
      >
        <template #default="{ row }">
          {{ row.columnDescription || '-' }}
        </template>
      </el-table-column>
      <el-table-column
        prop="isVisible"
        :label="t('semantic.column.visibility')"
        width="100"
        align="center"
      >
        <template #default="{ row }">
          <el-tag :type="row.isVisible ? 'success' : 'info'" size="small">
            {{ row.isVisible ? t('semantic.column.visible') : t('semantic.column.hidden') }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column :label="t('semantic.column.physicalStatus')" width="120" align="center">
        <template #default="{ row }">
          <el-tag :type="row.hasPhysicalColumn ? 'success' : 'warning'" size="small">
            {{
              row.hasPhysicalColumn ? t('semantic.column.present') : t('semantic.column.missing')
            }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column
        prop="effective"
        :label="t('semantic.column.effective')"
        width="100"
        align="center"
      >
        <template #default="{ row }">
          <el-tag :type="row.effective ? 'success' : 'warning'" size="small">
            {{ row.effective ? t('semantic.column.valid') : t('semantic.column.invalid') }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column
        :label="t('semantic.column.invalidReason')"
        min-width="160"
        show-overflow-tooltip
      >
        <template #default="{ row }">
          {{ row.invalidReason || '-' }}
        </template>
      </el-table-column>
      <el-table-column :label="t('common.updatedAt')" width="180">
        <template #default="{ row }">
          {{ formatDateTime(row.updateTime) }}
        </template>
      </el-table-column>
      <el-table-column :label="t('common.actions')" width="150" fixed="right">
        <template #default="{ row }">
          <el-button
            v-permission="'semantic:column:update'"
            link
            type="primary"
            size="small"
            @click="handleOpenEdit(row)"
          >
            {{ t('common.edit') }}
          </el-button>
          <el-button
            v-permission="'semantic:column:update'"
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

    <el-dialog
      v-model="dialogVisible"
      :title="t('semantic.column.editTitle')"
      width="640px"
      :close-on-click-modal="false"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="auto">
        <el-form-item
          :label="t('semantic.column.tableName')"
          prop="tableName"
          :error="fieldErrors.tableName"
        >
          <el-input v-model="form.tableName" disabled />
        </el-form-item>
        <el-form-item
          :label="t('semantic.column.columnName')"
          prop="columnName"
          :error="fieldErrors.columnName"
        >
          <el-input v-model="form.columnName" disabled />
        </el-form-item>
        <el-form-item
          :label="t('semantic.column.semanticDescription')"
          prop="columnDescription"
          :error="fieldErrors.columnDescription"
        >
          <el-input
            v-model="form.columnDescription"
            type="textarea"
            :rows="4"
            :placeholder="t('semantic.column.semanticDescriptionPlaceholder')"
          />
        </el-form-item>
        <el-form-item
          :label="t('semantic.column.semanticType')"
          prop="semanticType"
          :error="fieldErrors.semanticType"
        >
          <el-select
            v-model="form.semanticType"
            :placeholder="t('semantic.column.semanticTypePlaceholder')"
            clearable
          >
            <el-option
              v-for="option in semanticTypeOptions"
              :key="option.value"
              :label="option.label"
              :value="option.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item
          :label="t('semantic.column.visibility')"
          prop="isVisible"
          :error="fieldErrors.isVisible"
        >
          <el-switch
            v-model="form.isVisible"
            :active-text="t('semantic.column.visible')"
            :inactive-text="t('semantic.column.hidden')"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">{{ t('common.cancel') }}</el-button>
        <el-button type="primary" :loading="submitLoading" @click="handleSubmit">
          {{ t('common.confirm') }}
        </el-button>
      </template>
    </el-dialog>
  </section>
</template>

<style scoped>
  .section-header {
    justify-content: space-between;
  }

  .section-header h3 {
    font-size: 16px;
    color: var(--app-text-primary);
    margin-bottom: 6px;
    font-weight: 600;
  }

  .error-banner {
    margin-bottom: 16px;
  }

  .pagination-wrap {
    margin-top: 20px;
  }
</style>
