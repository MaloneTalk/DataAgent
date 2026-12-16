<!--
 * Copyright (C) 2026 github.com/MaloneTalk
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
    name: [{ required: true, message: '请输入接入点名称', trigger: 'blur' }],
    provider: [{ required: true, message: '请选择模型/API格式提供商', trigger: 'change' }],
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
        ElMessage.success('接入点已创建');
      } else {
        await updateModelEndpoint(editingId.value, payload);
        ElMessage.success('接入点已更新');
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
        ElMessage.success('接入点已停用');
      } else {
        await enableModelEndpoint(row.id);
        ElMessage.success('接入点已启用');
      }
      await loadAll();
    } catch {
      // 错误由统一请求拦截器提示
    }
  }

  async function remove(row: ModelEndpoint) {
    try {
      await ElMessageBox.confirm(
        `确定要删除接入点「${row.name}」吗？被模型配置引用的接入点不能删除。`,
        '提示',
        { confirmButtonText: '删除', cancelButtonText: '取消', type: 'warning' },
      );
      await deleteModelEndpoint(row.id);
      ElMessage.success('接入点已删除');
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
        接入点是用户可选择的模型/API格式提供商与 baseUrl 白名单。
      </span>
      <el-button v-if="canUpdate" type="primary" @click="openCreate">新增接入点</el-button>
    </div>

    <el-table v-loading="loading" :data="endpoints" style="width: 100%">
      <el-table-column prop="name" label="名称" min-width="140" />
      <el-table-column label="模型/API格式提供商" min-width="190">
        <template #default="{ row }">{{ providerLabel(row.provider) }}</template>
      </el-table-column>
      <el-table-column label="Base URL" min-width="240">
        <template #default="{ row }">{{ row.baseUrl || '使用默认地址' }}</template>
      </el-table-column>
      <el-table-column prop="description" label="描述" min-width="160" />
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-tag :type="row.status === 'ACTIVE' ? 'success' : 'info'">
            {{ row.status === 'ACTIVE' ? '已启用' : '已停用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="创建时间" min-width="170">
        <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="220">
        <template #default="{ row }">
          <el-button v-if="canUpdate" link type="primary" @click="openEdit(row)">编辑</el-button>
          <el-button
            v-if="canSetStatus"
            link
            :type="row.status === 'ACTIVE' ? 'warning' : 'success'"
            @click="toggleStatus(row)"
          >
            {{ row.status === 'ACTIVE' ? '停用' : '启用' }}
          </el-button>
          <el-button v-if="canUpdate" link type="danger" @click="remove(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog
      v-model="dialogVisible"
      :title="editingId == null ? '新增接入点' : '编辑接入点'"
      width="600px"
      :close-on-click-modal="false"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="150px">
        <el-form-item label="名称" prop="name">
          <el-input v-model="form.name" placeholder="例如 DeepSeek 官方" />
        </el-form-item>
        <el-form-item label="模型/API格式提供商" prop="provider">
          <el-select
            v-model="form.provider"
            placeholder="请选择模型/API格式提供商"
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
          <el-input v-model="form.baseUrl" placeholder="留空使用该模型/API格式提供商的默认地址" />
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="form.description" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button :disabled="submitLoading" @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitLoading" @click="submit">保存</el-button>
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
