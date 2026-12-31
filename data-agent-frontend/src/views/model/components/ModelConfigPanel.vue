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
  import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue';
  import { useI18n } from 'vue-i18n';
  import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus';
  import {
    createMyModel,
    createSharedModel,
    deleteMyModel,
    deleteSharedModel,
    disableMyModel,
    disableSharedModel,
    enableMyModel,
    enableSharedModel,
    fetchModelEndpointOptions,
    fetchModelEndpoints,
    fetchMyModels,
    fetchProviders,
    fetchSharedModels,
    testMyModel,
    testSharedModel,
    updateMyModel,
    updateSharedModel,
    type ModelConfig,
    type ModelEndpointOption,
    type ModelProviderDescriptor,
  } from '@/api/model';
  import { formatDateTime } from '@/utils/dateTime';

  const { t } = useI18n();

  const props = defineProps<{
    scope: 'shared' | 'mine';
    active: boolean;
    canUpdate: boolean;
    canSetStatus: boolean;
    canTest: boolean;
  }>();

  const configs = ref<ModelConfig[]>([]);
  const endpoints = ref<ModelEndpointOption[]>([]);
  const providers = ref<ModelProviderDescriptor[]>([]);
  const loading = ref(false);
  const optionsLoading = ref(false);
  const dialogVisible = ref(false);
  const submitLoading = ref(false);
  const testLoading = ref(false);
  const testingRowId = ref<number | null>(null);
  const editingId = ref<number | null>(null);
  const editingHasApiKey = ref(false);
  const clearApiKey = ref(false);
  const formRef = ref<FormInstance>();
  const form = reactive({
    name: '',
    endpointId: undefined as number | undefined,
    modelName: '',
    apiKey: '',
    thinkingEnabled: false,
    description: '',
  });

  const isShared = computed(() => props.scope === 'shared');
  const canClearApiKey = computed(
    () =>
      editingId.value != null &&
      editingHasApiKey.value &&
      selectedProvider.value?.requiresApiKey === false,
  );

  const selectedProvider = computed<ModelProviderDescriptor | undefined>(() => {
    const endpoint = endpoints.value.find(item => item.id === form.endpointId);
    if (!endpoint) return undefined;
    return providers.value.find(item => item.provider === endpoint.provider);
  });

  const rules = computed<FormRules>(() => ({
    name: [{ required: true, message: t('model.config.form.nameRequired'), trigger: 'blur' }],
    endpointId: [
      { required: true, message: t('model.config.form.endpointRequired'), trigger: 'change' },
    ],
    modelName: [
      { required: true, message: t('model.config.form.modelNameRequired'), trigger: 'blur' },
    ],
    apiKey:
      editingId.value == null && selectedProvider.value?.requiresApiKey !== false
        ? [{ required: true, message: t('model.config.form.apiKeyRequired'), trigger: 'blur' }]
        : [],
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

  watch(canClearApiKey, canClear => {
    if (!canClear) clearApiKey.value = false;
  });

  async function fetchEndpointOptions() {
    if (isShared.value) {
      const list = await fetchModelEndpoints();
      return list
        .filter(item => item.status === 'ACTIVE')
        .map(item => ({
          id: item.id,
          name: item.name,
          provider: item.provider,
          baseUrl: item.baseUrl,
        }));
    }
    return fetchModelEndpointOptions();
  }

  async function loadOptions() {
    optionsLoading.value = true;
    try {
      const [endpointList, providerList] = await Promise.all([
        fetchEndpointOptions(),
        fetchProviders(),
      ]);
      endpoints.value = endpointList;
      providers.value = providerList;
    } finally {
      optionsLoading.value = false;
    }
  }

  async function loadAll() {
    loading.value = true;
    try {
      const configRequest = isShared.value ? fetchSharedModels() : fetchMyModels();
      const optionsRequest = loadOptions();
      const [configList] = await Promise.all([configRequest, optionsRequest]);
      configs.value = configList;
    } finally {
      loading.value = false;
    }
  }

  function endpointLabel(endpoint: ModelEndpointOption) {
    const detail = `${endpoint.provider}${endpoint.baseUrl ? ' / ' + endpoint.baseUrl : ''}`;
    return t('model.endpointLabel', { name: endpoint.name, detail });
  }

  async function openCreate() {
    editingId.value = null;
    editingHasApiKey.value = false;
    clearApiKey.value = false;
    form.name = '';
    form.endpointId = undefined;
    form.modelName = '';
    form.apiKey = '';
    form.thinkingEnabled = false;
    form.description = '';
    dialogVisible.value = true;
    await loadOptions();
    form.endpointId = endpoints.value[0]?.id;
    await nextTick();
    formRef.value?.clearValidate();
  }

  async function openEdit(row: ModelConfig) {
    editingId.value = row.id;
    editingHasApiKey.value = row.hasApiKey;
    clearApiKey.value = false;
    form.name = row.name;
    form.endpointId = row.endpointId;
    form.modelName = row.modelName;
    form.apiKey = '';
    form.thinkingEnabled = Boolean(row.thinkingEnabled);
    form.description = row.description ?? '';
    dialogVisible.value = true;
    await loadOptions();
    await nextTick();
    formRef.value?.clearValidate();
  }

  function buildPayload() {
    const apiKey = form.apiKey.trim();
    return {
      name: form.name.trim(),
      endpointId: form.endpointId!,
      modelName: form.modelName.trim(),
      apiKey: clearApiKey.value ? undefined : apiKey || undefined,
      clearApiKey: clearApiKey.value || undefined,
      thinkingEnabled: form.thinkingEnabled,
      description: form.description.trim() || undefined,
    };
  }

  async function submit() {
    if (submitLoading.value || !formRef.value) return;
    const valid = await formRef.value.validate().catch(() => false);
    if (!valid) return;
    submitLoading.value = true;
    try {
      const payload = buildPayload();
      if (editingId.value == null) {
        if (isShared.value) await createSharedModel(payload);
        else await createMyModel(payload);
        ElMessage.success(t('model.config.created'));
      } else {
        if (isShared.value) await updateSharedModel(editingId.value, payload);
        else await updateMyModel(editingId.value, payload);
        ElMessage.success(t('model.config.updated'));
      }
      dialogVisible.value = false;
      await loadAll();
    } catch {
      // 错误由统一请求拦截器提示
    } finally {
      submitLoading.value = false;
    }
  }

  async function testConnection() {
    if (testLoading.value) return;
    if (!form.endpointId || !form.modelName.trim()) {
      ElMessage.warning(t('model.config.testNeedInput'));
      return;
    }
    testLoading.value = true;
    try {
      const payload = {
        configId: clearApiKey.value ? undefined : (editingId.value ?? undefined),
        endpointId: form.endpointId,
        modelName: form.modelName.trim(),
        apiKey: clearApiKey.value ? undefined : form.apiKey.trim() || undefined,
        thinkingEnabled: form.thinkingEnabled,
      };
      const result = isShared.value ? await testSharedModel(payload) : await testMyModel(payload);
      showTestResult(result);
    } catch {
      // 错误由统一请求拦截器提示
    } finally {
      testLoading.value = false;
    }
  }

  async function testRow(row: ModelConfig) {
    if (testingRowId.value != null) return;
    testingRowId.value = row.id;
    try {
      const payload = {
        configId: row.id,
        endpointId: row.endpointId,
        modelName: row.modelName,
        thinkingEnabled: Boolean(row.thinkingEnabled),
      };
      const result = isShared.value ? await testSharedModel(payload) : await testMyModel(payload);
      showTestResult(result);
    } catch {
      // 错误由统一请求拦截器提示
    } finally {
      testingRowId.value = null;
    }
  }

  function showTestResult(result: {
    success: boolean;
    message: string;
    latencyMs?: number | null;
  }) {
    const suffix =
      result.latencyMs != null ? t('model.config.latencySuffix', { ms: result.latencyMs }) : '';
    if (result.success) {
      ElMessage.success(`${t('model.config.testSuccess')}${suffix}`);
    } else {
      ElMessage.error(`${t('model.config.testFailed')}${suffix}`);
    }
  }

  async function toggleStatus(row: ModelConfig) {
    try {
      if (isShared.value) {
        if (row.status === 'ACTIVE') await disableSharedModel(row.id);
        else await enableSharedModel(row.id);
      } else if (row.status === 'ACTIVE') {
        await disableMyModel(row.id);
      } else {
        await enableMyModel(row.id);
      }
      ElMessage.success(
        row.status === 'ACTIVE' ? t('model.status.disabled') : t('model.status.enabled'),
      );
      await loadAll();
    } catch {
      // 错误由统一请求拦截器提示
    }
  }

  async function remove(row: ModelConfig) {
    try {
      await ElMessageBox.confirm(
        t('model.config.deleteConfirm', { name: row.name }),
        t('common.tip'),
        {
          confirmButtonText: t('common.delete'),
          cancelButtonText: t('common.cancel'),
          type: 'warning',
        },
      );
      if (isShared.value) await deleteSharedModel(row.id);
      else await deleteMyModel(row.id);
      ElMessage.success(t('model.config.deleted'));
      await loadAll();
    } catch {
      // 用户取消或错误已由统一请求拦截器处理
    }
  }
</script>

<template>
  <div>
    <div class="panel-toolbar">
      <span class="panel-toolbar__hint">
        {{ isShared ? t('model.hint.shared') : t('model.hint.mine') }}
      </span>
      <el-button v-if="canUpdate" type="primary" @click="openCreate">
        {{ t('model.config.createTitle') }}
      </el-button>
    </div>

    <el-table v-loading="loading" :data="configs" style="width: 100%">
      <el-table-column prop="name" :label="t('common.name')" min-width="140" />
      <el-table-column :label="t('model.endpoint.label')" min-width="160">
        <template #default="{ row }">
          {{ row.endpointName || '-' }}
          <span v-if="row.provider" class="sub-text">
            {{ t('model.providerSuffix', { provider: row.provider }) }}
          </span>
        </template>
      </el-table-column>
      <el-table-column prop="modelName" :label="t('model.config.form.modelName')" min-width="150" />
      <el-table-column label="Base URL" min-width="220">
        <template #default="{ row }">{{ row.baseUrl || t('model.defaultAddress') }}</template>
      </el-table-column>
      <el-table-column label="API Key" width="100">
        <template #default="{ row }">
          <el-tag :type="row.hasApiKey ? 'success' : 'info'">
            {{
              row.hasApiKey
                ? t('model.config.apiKey.configured')
                : t('model.config.apiKey.notConfigured')
            }}
          </el-tag>
        </template>
      </el-table-column>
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
      <el-table-column :label="t('common.actions')" width="340">
        <template #default="{ row }">
          <el-button
            v-if="canTest"
            link
            type="primary"
            :loading="testingRowId === row.id"
            @click="testRow(row)"
          >
            {{ t('model.action.test') }}
          </el-button>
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
      :title="editingId == null ? t('model.config.createTitle') : t('model.config.editTitle')"
      width="640px"
      :close-on-click-modal="false"
    >
      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        :validate-on-rule-change="false"
        label-width="auto"
      >
        <el-form-item :label="t('model.config.form.name')" prop="name">
          <el-input v-model="form.name" :placeholder="t('model.config.form.namePlaceholder')" />
        </el-form-item>
        <el-form-item :label="t('model.config.form.endpoint')" prop="endpointId">
          <el-select
            v-model="form.endpointId"
            :placeholder="t('model.config.form.endpointPlaceholder')"
            :loading="optionsLoading"
            style="width: 100%"
          >
            <el-option
              v-for="endpoint in endpoints"
              :key="endpoint.id"
              :label="endpointLabel(endpoint)"
              :value="endpoint.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item :label="t('model.config.form.modelName')" prop="modelName">
          <el-input
            v-model="form.modelName"
            :placeholder="t('model.config.form.modelNamePlaceholder')"
          />
        </el-form-item>
        <el-form-item label="API Key" prop="apiKey">
          <el-input
            v-model="form.apiKey"
            type="password"
            show-password
            :disabled="clearApiKey"
            :placeholder="
              editingId == null
                ? t('model.config.form.apiKeyPlaceholder')
                : t('model.config.form.apiKeyKeepPlaceholder')
            "
          />
          <el-checkbox v-if="canClearApiKey" v-model="clearApiKey">
            {{ t('model.config.clearApiKey') }}
          </el-checkbox>
        </el-form-item>
        <el-form-item
          v-if="selectedProvider?.supportsThinking"
          :label="t('model.config.form.thinking')"
        >
          <el-switch v-model="form.thinkingEnabled" />
        </el-form-item>
        <el-form-item :label="t('common.description')">
          <el-input v-model="form.description" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button v-if="canTest" :loading="testLoading" @click="testConnection">
          {{ t('model.config.testConnection') }}
        </el-button>
        <el-button :disabled="submitLoading" @click="dialogVisible = false">
          {{ t('common.cancel') }}
        </el-button>
        <el-button v-if="canUpdate" type="primary" :loading="submitLoading" @click="submit">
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

  .sub-text {
    color: var(--app-text-secondary);
    font-size: 12px;
  }
</style>
