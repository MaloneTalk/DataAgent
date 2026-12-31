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
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 -->

<script setup lang="ts">
  import { computed, onMounted, reactive, ref } from 'vue';
  import { useI18n } from 'vue-i18n';
  import type { FormInstance, FormRules } from 'element-plus';
  import { ElMessage, ElMessageBox } from 'element-plus';
  import HelpTip from '@/components/common/HelpTip.vue';
  import { usePagedList } from '@/composables/usePagedList';
  import { useFieldErrors } from '@/composables/useFieldErrors';
  import {
    getDomainPage,
    createDomain,
    updateDomain,
    deleteDomain,
    type DomainInfo,
  } from '@/api/domain';
  import { formatDateTime } from '@/utils/dateTime';

  const { t } = useI18n();

  interface DomainEditForm {
    name: string;
    description: string;
  }

  const {
    loading: domainLoading,
    error: domainError,
    rows: domainRows,
    page: domainPage,
    loadPage: loadDomainPage,
    handlePageChange: handleDomainPageChange,
    handleSizeChange: handleDomainSizeChange,
  } = usePagedList<DomainInfo>(getDomainPage);

  const domainDialogVisible = ref(false);
  const domainSubmitLoading = ref(false);
  const domainFormRef = ref<FormInstance>();
  const domainForm = reactive<DomainEditForm>({
    name: '',
    description: '',
  });
  const {
    fieldErrors: domainFieldErrors,
    clearFieldErrors: clearDomainFieldErrors,
    applyFieldErrors: applyDomainFieldErrors,
  } = useFieldErrors(domainForm);
  const selectedDomain = ref<DomainInfo | null>(null);

  const domainRules = computed<FormRules<DomainEditForm>>(() => ({
    name: [{ required: true, message: t('semantic.domain.nameRequired'), trigger: 'blur' }],
    description: [
      {
        required: true,
        whitespace: true,
        message: t('semantic.domain.descriptionRequired'),
        trigger: 'blur',
      },
    ],
  }));

  const handleOpenDomainCreate = () => {
    clearDomainFieldErrors();
    selectedDomain.value = null;
    Object.assign(domainForm, {
      name: '',
      description: '',
    });
    domainDialogVisible.value = true;
  };

  const handleOpenDomainEdit = (row: DomainInfo) => {
    clearDomainFieldErrors();
    selectedDomain.value = row;
    Object.assign(domainForm, {
      name: row.name,
      description: row.description ?? '',
    });
    domainDialogVisible.value = true;
  };

  const handleSubmitDomain = async () => {
    if (!domainFormRef.value) {
      return;
    }

    clearDomainFieldErrors();
    const valid = await domainFormRef.value.validate().catch(() => false);
    if (!valid) {
      return;
    }

    domainSubmitLoading.value = true;
    try {
      const payload = {
        name: domainForm.name.trim(),
        description: domainForm.description.trim(),
      };

      if (selectedDomain.value) {
        await updateDomain(selectedDomain.value.id, payload);
        ElMessage.success(t('semantic.domain.updated'));
      } else {
        await createDomain(payload);
        ElMessage.success(t('semantic.domain.created'));
      }

      domainDialogVisible.value = false;
      await loadDomainPage();
    } catch (error) {
      applyDomainFieldErrors(error);
    } finally {
      domainSubmitLoading.value = false;
    }
  };

  const handleDeleteDomain = async (row: DomainInfo) => {
    try {
      await ElMessageBox.confirm(
        t('semantic.domain.deleteConfirm', { name: row.name }),
        t('common.tip'),
        {
          type: 'warning',
          confirmButtonText: t('common.confirm'),
          cancelButtonText: t('common.cancel'),
        },
      );
      await deleteDomain(row.id);
      ElMessage.success(t('semantic.domain.deleted'));
      await loadDomainPage();
    } catch {
      // ignore cancel
    }
  };

  onMounted(() => {
    void loadDomainPage();
  });
</script>

<template>
  <section class="table-panel">
    <div class="page-header">
      <h2 class="page-title page-title-with-help">
        {{ t('semantic.domain.title') }}
        <HelpTip>
          <strong>{{ t('semantic.domain.helpTitle') }}</strong>
          {{ t('semantic.domain.helpContent') }}
        </HelpTip>
      </h2>
    </div>

    <div class="section-header">
      <div class="section-header-actions">
        <el-button
          v-permission="'semantic:domain:create'"
          type="primary"
          @click="handleOpenDomainCreate"
        >
          {{ t('semantic.domain.add') }}
        </el-button>
        <el-tag type="primary" effect="plain">
          {{ t('semantic.domain.total', { total: domainPage.total }) }}
        </el-tag>
      </div>
    </div>

    <el-table v-loading="domainLoading" :data="domainRows" class="semantic-table">
      <el-table-column prop="name" :label="t('semantic.domain.name')" min-width="200" />
      <el-table-column
        prop="description"
        :label="t('common.description')"
        min-width="300"
        show-overflow-tooltip
      >
        <template #default="{ row }">
          {{ row.description || '-' }}
        </template>
      </el-table-column>
      <el-table-column :label="t('common.createdAt')" width="180">
        <template #default="{ row }">
          {{ formatDateTime(row.createTime) }}
        </template>
      </el-table-column>
      <el-table-column :label="t('common.updatedAt')" width="180">
        <template #default="{ row }">
          {{ formatDateTime(row.updateTime) }}
        </template>
      </el-table-column>
      <el-table-column :label="t('common.actions')" width="180" fixed="right">
        <template #default="{ row }">
          <el-button
            v-permission="'semantic:domain:update'"
            link
            type="primary"
            @click="handleOpenDomainEdit(row)"
          >
            {{ t('common.edit') }}
          </el-button>
          <el-button
            v-permission="'semantic:domain:delete'"
            link
            type="danger"
            @click="handleDeleteDomain(row)"
          >
            {{ t('common.delete') }}
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <div v-if="domainError" class="semantic-error-tip">
      {{ t('semantic.domain.loadFailed', { error: domainError }) }}
    </div>

    <div class="pagination-wrap">
      <el-pagination
        background
        layout="total, sizes, prev, pager, next"
        :current-page="domainPage.page"
        :page-size="domainPage.pageSize"
        :page-sizes="[10, 20, 50]"
        :total="domainPage.total"
        @current-change="handleDomainPageChange"
        @size-change="handleDomainSizeChange"
      />
    </div>

    <el-dialog
      v-model="domainDialogVisible"
      :title="selectedDomain ? t('semantic.domain.editTitle') : t('semantic.domain.createTitle')"
      width="640px"
    >
      <el-form ref="domainFormRef" :model="domainForm" :rules="domainRules" label-width="auto">
        <el-form-item
          :label="t('semantic.domain.name')"
          prop="name"
          :error="domainFieldErrors.name"
        >
          <el-input v-model="domainForm.name" :placeholder="t('semantic.domain.namePlaceholder')" />
        </el-form-item>
        <el-form-item
          :label="t('common.description')"
          prop="description"
          :error="domainFieldErrors.description"
        >
          <el-input
            v-model="domainForm.description"
            type="textarea"
            :rows="4"
            :placeholder="t('semantic.domain.descriptionPlaceholder')"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="domainDialogVisible = false">{{ t('common.cancel') }}</el-button>
        <el-button type="primary" :loading="domainSubmitLoading" @click="handleSubmitDomain">
          {{ t('common.save') }}
        </el-button>
      </template>
    </el-dialog>
  </section>
</template>

<style scoped>
  .pagination-wrap {
    margin-top: 20px;
  }
</style>
