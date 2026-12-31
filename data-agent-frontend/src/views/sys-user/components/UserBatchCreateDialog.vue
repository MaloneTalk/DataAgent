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
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 -->

<script setup lang="ts">
  import { computed, nextTick, reactive, ref } from 'vue';
  import { ElMessage, type FormInstance, type FormRules } from 'element-plus';
  import * as sysUserApi from '@/api/sysUser';
  import type {
    BatchCreatedUserResponse,
    BatchCreateUserRequest,
    BatchPasswordMode,
    BatchUsernameMode,
  } from '@/api/sysUser';
  import type { RoleResponse } from '@/api/sysRole';
  import { downloadCsv } from '@/utils/csv';
  import { useI18n } from 'vue-i18n';

  defineProps<{ roleOptions: RoleResponse[] }>();
  const emit = defineEmits<{ saved: [] }>();
  const { t } = useI18n();

  const visible = ref(false);
  const saving = ref(false);
  const formRef = ref<FormInstance>();
  const results = ref<BatchCreatedUserResponse[]>([]);

  const form = reactive({
    roleId: 0,
    usernameMode: 'GENERATED' as BatchUsernameMode,
    usernamePrefix: '',
    count: 10,
    displayNamePrefix: '',
    accountsText: '',
    passwordMode: 'UNIFORM' as BatchPasswordMode,
    password: '',
    passwordPrefix: '',
  });

  const showingResult = computed(() => results.value.length > 0);

  const rules = computed<FormRules<typeof form>>(() => ({
    usernamePrefix:
      form.usernameMode === 'GENERATED'
        ? [{ required: true, message: t('system.user.usernamePrefixRequired'), trigger: 'blur' }]
        : [],
    count:
      form.usernameMode === 'GENERATED'
        ? [
            {
              validator: (_rule, value, callback) => {
                if (!Number.isInteger(value) || value < 1 || value > 100) {
                  callback(new Error(t('system.user.batchCountRange')));
                  return;
                }
                callback();
              },
              trigger: 'change',
            },
          ]
        : [],
    accountsText:
      form.usernameMode === 'LIST'
        ? [{ required: true, message: t('system.user.accountsRequired'), trigger: 'blur' }]
        : [],
    password:
      form.passwordMode === 'UNIFORM'
        ? [
            { required: true, message: t('system.user.passwordRequired'), trigger: 'blur' },
            { min: 6, message: t('system.user.passwordLength'), trigger: 'blur' },
          ]
        : [],
    passwordPrefix:
      form.passwordMode === 'PREFIX'
        ? [{ required: true, message: t('system.user.passwordPrefixRequired'), trigger: 'blur' }]
        : [],
  }));

  function openCreate() {
    results.value = [];
    form.roleId = 0;
    form.usernameMode = 'GENERATED';
    form.usernamePrefix = '';
    form.count = 10;
    form.displayNamePrefix = '';
    form.accountsText = '';
    form.passwordMode = 'UNIFORM';
    form.password = '';
    form.passwordPrefix = '';
    visible.value = true;
    nextTick(() => formRef.value?.clearValidate());
  }

  function parseAccounts() {
    return form.accountsText
      .split(/\r?\n/)
      .map(line => line.trim())
      .filter(Boolean)
      .map(line => {
        const [username, ...rest] = line.split(/[,，]/);
        const displayName = rest.join(',').trim();
        return displayName
          ? { username: username.trim(), displayName }
          : { username: username.trim() };
      });
  }

  function buildPayload(): BatchCreateUserRequest {
    const payload: BatchCreateUserRequest = {
      roleId: form.roleId,
      usernameMode: form.usernameMode,
      passwordMode: form.passwordMode,
    };
    if (form.usernameMode === 'GENERATED') {
      payload.usernamePrefix = form.usernamePrefix;
      payload.count = form.count;
      if (form.displayNamePrefix.trim()) payload.displayNamePrefix = form.displayNamePrefix;
    } else {
      payload.accounts = parseAccounts();
    }
    if (form.passwordMode === 'UNIFORM') {
      payload.password = form.password;
    } else {
      payload.passwordPrefix = form.passwordPrefix;
    }
    return payload;
  }

  async function onSubmit() {
    if (!formRef.value || saving.value) return;
    const valid = await formRef.value.validate().catch(() => false);
    if (!valid) return;
    saving.value = true;
    try {
      results.value = await sysUserApi.batchCreateUsers(buildPayload());
      ElMessage.success(t('system.user.batchCreateSuccess'));
      emit('saved');
    } catch {
      // 请求层统一提示
    } finally {
      saving.value = false;
    }
  }

  async function copyAll() {
    const text = results.value
      .map(item => `${item.username}\t${item.displayName}\t${item.initialPassword}`)
      .join('\n');
    try {
      await navigator.clipboard.writeText(text);
      ElMessage.success(t('common.copied'));
    } catch {
      ElMessage.error(t('system.user.copyFailed'));
    }
  }

  function exportCsv() {
    const now = new Date();
    const pad = (value: number) => String(value).padStart(2, '0');
    const stamp = `${now.getFullYear()}${pad(now.getMonth() + 1)}${pad(now.getDate())}-${pad(now.getHours())}${pad(now.getMinutes())}${pad(now.getSeconds())}`;
    downloadCsv(
      `batch-users-${stamp}.csv`,
      [t('system.user.username'), t('system.user.displayName'), t('system.user.initialPassword')],
      results.value.map(item => [item.username, item.displayName, item.initialPassword]),
    );
  }

  defineExpose({ openCreate });
</script>

<template>
  <el-dialog
    v-model="visible"
    :title="showingResult ? t('system.user.batchResultTitle') : t('system.user.batchCreate')"
    width="720px"
    :close-on-click-modal="false"
    :close-on-press-escape="!saving"
    :show-close="!saving"
  >
    <template v-if="!showingResult">
      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        :disabled="saving"
        label-width="auto"
        @submit.prevent="onSubmit"
      >
        <el-form-item :label="t('system.user.role')" prop="roleId">
          <el-select
            v-model="form.roleId"
            :placeholder="t('system.user.rolePlaceholder')"
            style="width: 100%"
          >
            <el-option :value="0" :label="t('system.user.unassigned')" />
            <el-option v-for="r in roleOptions" :key="r.id" :value="r.id" :label="r.name" />
          </el-select>
        </el-form-item>
        <el-form-item :label="t('system.user.usernameMode')">
          <el-radio-group v-model="form.usernameMode">
            <el-radio value="GENERATED">{{ t('system.user.modeGenerated') }}</el-radio>
            <el-radio value="LIST">{{ t('system.user.modeList') }}</el-radio>
          </el-radio-group>
        </el-form-item>
        <template v-if="form.usernameMode === 'GENERATED'">
          <el-form-item :label="t('system.user.usernamePrefix')" prop="usernamePrefix">
            <el-input
              v-model="form.usernamePrefix"
              :placeholder="t('system.user.usernamePrefixPlaceholder')"
            />
          </el-form-item>
          <el-form-item :label="t('system.user.count')" prop="count">
            <el-input-number v-model="form.count" :min="1" :max="100" :step="1" />
          </el-form-item>
          <el-form-item :label="t('system.user.displayNamePrefix')">
            <el-input
              v-model="form.displayNamePrefix"
              :placeholder="t('system.user.displayNamePrefixPlaceholder')"
            />
          </el-form-item>
        </template>
        <template v-else>
          <el-form-item :label="t('system.user.accounts')" prop="accountsText">
            <el-input
              v-model="form.accountsText"
              type="textarea"
              :rows="5"
              :placeholder="t('system.user.accountsPlaceholder')"
            />
          </el-form-item>
        </template>
        <el-form-item :label="t('system.user.passwordMode')">
          <el-radio-group v-model="form.passwordMode">
            <el-radio value="UNIFORM">{{ t('system.user.passwordUniform') }}</el-radio>
            <el-radio value="PREFIX">{{ t('system.user.passwordPrefixMode') }}</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item
          v-if="form.passwordMode === 'UNIFORM'"
          :label="t('system.user.initialPassword')"
          prop="password"
        >
          <el-input
            v-model="form.password"
            type="password"
            show-password
            :placeholder="t('system.user.passwordPlaceholder')"
          />
        </el-form-item>
        <el-form-item v-else :label="t('system.user.passwordPrefix')" prop="passwordPrefix">
          <el-input
            v-model="form.passwordPrefix"
            :placeholder="t('system.user.passwordPrefixPlaceholder')"
          />
        </el-form-item>
      </el-form>
    </template>
    <template v-else>
      <el-alert
        :title="t('system.user.batchResultTip')"
        type="warning"
        :closable="false"
        show-icon
      />
      <el-table :data="results" border stripe style="width: 100%; margin-top: 16px">
        <el-table-column prop="username" :label="t('system.user.username')" min-width="140" />
        <el-table-column prop="displayName" :label="t('system.user.displayName')" min-width="140" />
        <el-table-column
          prop="initialPassword"
          :label="t('system.user.initialPassword')"
          min-width="180"
        >
          <template #default="{ row }">
            <code>{{ row.initialPassword }}</code>
          </template>
        </el-table-column>
      </el-table>
    </template>
    <template #footer>
      <template v-if="!showingResult">
        <el-button :disabled="saving" @click="visible = false">
          {{ t('common.cancel') }}
        </el-button>
        <el-button type="primary" :loading="saving" @click="onSubmit">
          {{ t('system.user.batchCreate') }}
        </el-button>
      </template>
      <template v-else>
        <el-button @click="exportCsv">{{ t('system.user.exportCsv') }}</el-button>
        <el-button @click="copyAll">{{ t('system.user.copyAll') }}</el-button>
        <el-button type="primary" @click="visible = false">{{ t('common.close') }}</el-button>
      </template>
    </template>
  </el-dialog>
</template>
