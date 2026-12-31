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
  import { computed, onMounted, reactive, ref, watch } from 'vue';
  import { useI18n } from 'vue-i18n';
  import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus';
  import {
    createModelEndpoint,
    deleteModelEndpoint,
    disableModelEndpoint,
    enableModelEndpoint,
    fetchModelEndpoints,
    fetchProviders,
    updateModelEndpoint,
    type ModelEndpoint,
    type ModelProviderDescriptor,
  } from '@/api/model';
  import { formatDateTime } from '@/utils/dateTime';

  const { t } = useI18n();

  const props = defineProps<{
    active: boolean;
    canUpdate: boolean;
    canSetStatus: boolean;
  }>();

  const endpoints = ref<ModelEndpoint[]>([]);
  const providers = ref<ModelProviderDescriptor[]>([]);
  const loading = ref(false);
  const dialogVisible = ref(false);
  const submitLoading = ref(false);
  const editingId = ref<number | null>(null);
  const formRef = ref<FormInstance>();
  const form = reactive({
    name: '',
    provider: '',
    baseUrl: '',
    description: '',
  });

  const rules = computed<FormRules>(() => ({
    name: [{ required: true, message: t('model.endpoint.form.nameRequired'), trigger: 'blur' }],
    provider: [
      { required: true, message: t('model.endpoint.form.providerRequired'), trigger: 'change' },
    ],
  }));

  onMounted(() => {
    if (props.active) void loadAll();
  });

  watch(
    () => props.active,
    active => {
      if (active) void loadAll();
    },
  );

  async function loadAll() {
    loading.value = true;
    try {
      const [endpointList, providerList] = await Promise.all([
        fetchModelEndpoints(),
        fetchProviders(),
      ]);
      endpoints.value = endpointList;
      providers.value = providerList;
    } finally {
      loading.value = false;
    }
  }

  function openCreate() {
    editingId.value = null;
    form.name = '';
    form.provider =
      providers.value.find(item => item.provider === 'openai')?.provider ??
      providers.value[0]?.provider ??
      '';
    form.baseUrl = '';
    form.description = '';
    formRef.value?.clearValidate();
    dialogVisible.value = true;
  }

  function openEdit(row: ModelEndpoint) {
    editingId.value = row.id;
    form.name = row.name;
    form.provider = row.provider;
    form.baseUrl = row.baseUrl ?? '';
    form.description = row.description ?? '';
    formRef.value?.clearValidate();
    dialogVisible.value = true;
  }

  async function submit() {
    if (submitLoading.value || !formRef.value) return;
    const valid = await formRef.value.validate().catch(() => false);
    if (!valid) return;
    submitLoading.value = true;
    try {
      const payload = {
        name: form.name.trim(),
        provider: form.provider,
        baseUrl: form.baseUrl.trim() || undefined,
        description: form.description.trim() || undefined,
      };
      if (editingId.value == null) {
        await createModelEndpoint(payload);
        ElMessage.success(t('model.endpoint.created'));
      } else {
        await updateModelEndpoint(editingId.value, payload);
        ElMessage.success(t('model.endpoint.updated'));
      }
      dialogVisible.value = false;
      await loadAll();
    } catch {
      // 错误由统一请求拦截器提示
    } finally {
      submitLoading.value = false;
    }
  }

  async function toggleStatus(row: ModelEndpoint) {
    try {
      if (row.status === 'ACTIVE') {
        await disableModelEndpoint(row.id);
        ElMessage.success(t('model.endpoint.disabled'));
      } else {
        await enableModelEndpoint(row.id);
        ElMessage.success(t('model.endpoint.enabled'));
      }
      await loadAll();
    } catch {
      // 错误由统一请求拦截器提示
    }
  }

  async function remove(row: ModelEndpoint) {
    try {
      await ElMessageBox.confirm(
        t('model.endpoint.deleteConfirm', { name: row.name }),
        t('common.tip'),
        {
          confirmButtonText: t('common.delete'),
          cancelButtonText: t('common.cancel'),
          type: 'warning',
        },
      );
      await deleteModelEndpoint(row.id);
      ElMessage.success(t('model.endpoint.deleted'));
      await loadAll();
    } catch {
      // 用户取消或错误已由统一请求拦截器处理
    }
  }

  function providerLabel(provider: string) {
    return providers.value.find(item => item.provider === provider)?.provider ?? provider;
  }
</script>

<template>
  <div>
    <div class="panel-toolbar">
      <span class="panel-toolbar__hint">
        {{ t('model.hint.endpoint') }}
      </span>
      <el-button v-if="canUpdate" type="primary" @click="openCreate">
        {{ t('model.endpoint.createTitle') }}
      </el-button>
    </div>

    <el-table v-loading="loading" :data="endpoints" style="width: 100%">
      <el-table-column prop="name" :label="t('common.name')" min-width="140" />
      <el-table-column :label="t('model.endpoint.providerLabel')" min-width="190">
        <template #default="{ row }">{{ providerLabel(row.provider) }}</template>
      </el-table-column>
      <el-table-column label="Base URL" min-width="240">
        <template #default="{ row }">{{ row.baseUrl || t('model.useDefaultAddress') }}</template>
      </el-table-column>
      <el-table-column prop="description" :label="t('common.description')" min-width="160" />
      <el-table-column :label="t('common.status')" width="100">
        <template #default="{ row }">
          <el-tag :type="row.status === 'ACTIVE' ? 'success' : 'info'">
            {{ row.status === 'ACTIVE' ? t('model.status.enabled') : t('model.status.disabled') }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column :label="t('common.createdAt')" min-width="170">
        <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
      </el-table-column>
      <el-table-column :label="t('common.actions')" width="280">
        <template #default="{ row }">
          <el-button v-if="canUpdate" link type="primary" @click="openEdit(row)">
            {{ t('common.edit') }}
          </el-button>
          <el-button
            v-if="canSetStatus"
            link
            :type="row.status === 'ACTIVE' ? 'warning' : 'success'"
            @click="toggleStatus(row)"
          >
            {{ row.status === 'ACTIVE' ? t('model.action.disable') : t('model.action.enable') }}
          </el-button>
          <el-button v-if="canUpdate" link type="danger" @click="remove(row)">
            {{ t('common.delete') }}
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog
      v-model="dialogVisible"
      :title="editingId == null ? t('model.endpoint.createTitle') : t('model.endpoint.editTitle')"
      width="600px"
      :close-on-click-modal="false"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="auto">
        <el-form-item :label="t('common.name')" prop="name">
          <el-input v-model="form.name" :placeholder="t('model.endpoint.form.namePlaceholder')" />
        </el-form-item>
        <el-form-item :label="t('model.endpoint.providerLabel')" prop="provider">
          <el-select
            v-model="form.provider"
            :placeholder="t('model.endpoint.form.providerPlaceholder')"
            style="width: 100%"
          >
            <el-option
              v-for="item in providers"
              :key="item.provider"
              :label="item.provider"
              :value="item.provider"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="Base URL">
          <el-input
            v-model="form.baseUrl"
            :placeholder="t('model.endpoint.form.baseUrlPlaceholder')"
          />
        </el-form-item>
        <el-form-item :label="t('common.description')">
          <el-input v-model="form.description" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button :disabled="submitLoading" @click="dialogVisible = false">
          {{ t('common.cancel') }}
        </el-button>
        <el-button type="primary" :loading="submitLoading" @click="submit">
          {{ t('common.save') }}
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
  .panel-toolbar {
    display: flex;
    justify-content: space-between;
    align-items: center;
    margin-bottom: 12px;
  }

  .panel-toolbar__hint {
    color: var(--app-text-secondary);
    font-size: 13px;
  }
</style>
