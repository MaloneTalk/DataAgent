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
  import { computed, onMounted, reactive, ref } from 'vue';
  import { useI18n } from 'vue-i18n';
  import type { FormInstance, FormRules } from 'element-plus';
  import { ElMessage } from 'element-plus';
  import { useFieldErrors } from '@/composables/useFieldErrors';
  import { useUserStore } from '@/stores/user';
  import { getDomainNames } from '@/api/domain';
  import {
    getColumnSemanticPage,
    updateTableSemantic,
    type ColumnSemanticInfo,
    type TableSemanticInfo,
  } from '@/api/semantic';

  interface TableEditForm {
    tableName: string;
    domain: string;
    tableDescription: string;
    dataGranularity: string;
    businessKeyColumns: string[];
    isVisible: boolean;
  }

  const { t } = useI18n();

  const props = defineProps<{ datasourceId: number; table: TableSemanticInfo }>();
  const emit = defineEmits<{ close: []; saved: [] }>();
  const domainOptions = ref<string[]>([]);
  const userStore = useUserStore();
  const columnOptions = ref<ColumnSemanticInfo[]>([]);
  const columnsLoading = ref(true);
  const columnsError = ref('');
  const canEditBusinessKey = computed(
    () =>
      props.table.businessKeyColumns !== null &&
      userStore.hasPermission('semantic:column:read') &&
      !columnsLoading.value &&
      !columnsError.value,
  );

  const dialogVisible = ref(true);
  const submitLoading = ref(false);
  const formRef = ref<FormInstance>();
  const form = reactive<TableEditForm>({
    tableName: props.table.tableName,
    domain: props.table.domain ?? '',
    tableDescription: props.table.tableDescription ?? '',
    dataGranularity: props.table.dataGranularity ?? '',
    businessKeyColumns: [...(props.table.businessKeyColumns ?? [])],
    isVisible: props.table.isVisible,
  });
  const { fieldErrors, clearFieldErrors, applyFieldErrors } = useFieldErrors(form);
  const rules = computed<FormRules<TableEditForm>>(() => ({
    tableName: [
      { required: true, message: t('semantic.tableEdit.tableNameRequired'), trigger: 'blur' },
    ],
  }));

  const handleSubmit = async () => {
    if (!formRef.value) return;
    clearFieldErrors();
    const valid = await formRef.value.validate().catch(() => false);
    if (!valid) return;
    submitLoading.value = true;
    try {
      await updateTableSemantic({
        datasourceId: props.datasourceId,
        tableName: form.tableName,
        domain: form.domain.trim() || undefined,
        tableDescription: form.tableDescription.trim() || undefined,
        dataGranularity: form.dataGranularity.trim() || undefined,
        businessKeyColumns: canEditBusinessKey.value ? form.businessKeyColumns : undefined,
        isVisible: form.isVisible,
      });
      ElMessage.success(t('common.updateSuccess'));
      dialogVisible.value = false;
      emit('saved');
    } catch (err) {
      applyFieldErrors(err);
    } finally {
      submitLoading.value = false;
    }
  };

  const loadColumns = async () => {
    try {
      if (!userStore.hasPermission('semantic:column:read')) return;
      let page = 1;
      while (true) {
        const result = await getColumnSemanticPage(props.table.tableName, {
          datasourceId: props.datasourceId,
          page: page++,
          pageSize: 100,
        });
        columnOptions.value.push(...result.items.filter(column => column.hasPhysicalColumn));
        if (!result.hasNext) break;
      }
    } catch {
      columnsError.value = t('semantic.tableEdit.columnsLoadFailed');
    } finally {
      columnsLoading.value = false;
    }
  };

  const loadDomains = async () => {
    if (!userStore.hasPermission('semantic:domain:read')) return;
    try {
      domainOptions.value = await getDomainNames();
    } catch {
      domainOptions.value = [];
    }
  };

  onMounted(() => Promise.all([loadDomains(), loadColumns()]));
</script>

<template>
  <el-dialog
    v-model="dialogVisible"
    :title="t('semantic.tableEdit.title')"
    width="640px"
    :close-on-click-modal="false"
    :close-on-press-escape="!submitLoading"
    :show-close="!submitLoading"
    @closed="emit('close')"
  >
    <el-form ref="formRef" :model="form" :rules="rules" label-width="auto">
      <el-form-item
        :label="t('semantic.tableEdit.tableName')"
        prop="tableName"
        :error="fieldErrors.tableName"
      >
        <el-input
          v-model="form.tableName"
          disabled
          :placeholder="t('semantic.tableEdit.tableNamePlaceholder')"
        />
      </el-form-item>
      <el-form-item
        :label="t('semantic.tableEdit.domain')"
        prop="domain"
        :error="fieldErrors.domain"
      >
        <el-select
          v-model="form.domain"
          :placeholder="t('semantic.tableEdit.domainPlaceholder')"
          filterable
          allow-create
          default-first-option
          clearable
        >
          <el-option
            v-for="domain in domainOptions"
            :key="domain"
            :label="domain"
            :value="domain"
          />
        </el-select>
      </el-form-item>
      <el-form-item
        :label="t('semantic.tableEdit.semanticDescription')"
        prop="tableDescription"
        :error="fieldErrors.tableDescription"
      >
        <el-input
          v-model="form.tableDescription"
          type="textarea"
          :rows="4"
          :placeholder="t('semantic.tableEdit.semanticDescriptionPlaceholder')"
        />
      </el-form-item>
      <el-form-item
        :label="t('semantic.tableEdit.dataGranularity')"
        prop="dataGranularity"
        :error="fieldErrors.dataGranularity"
      >
        <el-input
          v-model="form.dataGranularity"
          type="textarea"
          :rows="2"
          :placeholder="t('semantic.tableEdit.dataGranularityPlaceholder')"
        />
      </el-form-item>
      <el-form-item
        :label="t('semantic.tableEdit.businessKey')"
        prop="businessKeyColumns"
        :error="fieldErrors.businessKeyColumns"
      >
        <el-select
          v-model="form.businessKeyColumns"
          multiple
          filterable
          clearable
          :placeholder="t('semantic.tableEdit.businessKeyPlaceholder')"
          :loading="columnsLoading"
          :disabled="!canEditBusinessKey"
        >
          <el-option
            v-for="column in columnOptions"
            :key="column.columnName"
            :label="column.columnName"
            :value="column.columnName"
          />
        </el-select>
        <div class="key-help">
          {{ t('semantic.tableEdit.businessKeyHelp') }}
        </div>
        <el-text v-if="table.businessKeyInvalidReason" type="warning">
          {{ table.businessKeyInvalidReason }}
        </el-text>
        <el-text v-if="columnsError" type="danger">{{ columnsError }}</el-text>
        <el-text v-else-if="!columnsLoading && !canEditBusinessKey" type="info">
          {{ t('semantic.tableEdit.businessKeyPermission') }}
        </el-text>
      </el-form-item>
      <el-form-item
        :label="t('semantic.tableEdit.visibility')"
        prop="isVisible"
        :error="fieldErrors.isVisible"
      >
        <el-switch
          v-model="form.isVisible"
          :active-text="t('semantic.tableEdit.visible')"
          :inactive-text="t('semantic.tableEdit.hidden')"
        />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button :disabled="submitLoading" @click="dialogVisible = false">
        {{ t('common.cancel') }}
      </el-button>
      <el-button type="primary" :loading="submitLoading" @click="handleSubmit">
        {{ t('common.confirm') }}
      </el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
  .key-help {
    color: var(--el-text-color-secondary);
    font-size: 12px;
    line-height: 1.6;
    margin-top: 6px;
  }
</style>
