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
  import { computed, onMounted, reactive, ref } from 'vue';
  import type { FormInstance, FormRules } from 'element-plus';
  import { ElMessage, ElMessageBox } from 'element-plus';
  import { createUserPat, getUserPats, revokeUserPat, type UserPat } from '@/api/pat';
  import { formatDateTime } from '@/utils/dateTime';
  import { useI18n } from 'vue-i18n';

  const { t } = useI18n();

  const expiryOptions = computed(() => [
    { value: 30, label: t('system.pat.expiryDays', { days: 30 }) },
    { value: 90, label: t('system.pat.expiryDays', { days: 90 }) },
    { value: 180, label: t('system.pat.expiryDays', { days: 180 }) },
    { value: 365, label: t('system.pat.expiryDays', { days: 365 }) },
  ]);

  const pats = ref<UserPat[]>([]);
  const loading = ref(false);
  const error = ref(false);

  const createDialogVisible = ref(false);
  const createLoading = ref(false);
  const formRef = ref<FormInstance>();
  const form = reactive({
    name: '',
    scopes: [1] as number[],
    expiryDays: 90,
  });

  const rules = computed<FormRules>(() => ({
    name: [{ required: true, message: t('system.pat.nameRequired'), trigger: 'blur' }],
    scopes: [
      {
        validator: (_rule, value, callback) => {
          if (!Array.isArray(value) || value.length === 0) {
            callback(new Error(t('system.pat.scopeRequired')));
            return;
          }
          callback();
        },
        trigger: 'change',
      },
    ],
    expiryDays: [{ required: true, message: t('system.pat.expiryRequired'), trigger: 'change' }],
  }));

  const createdDialogVisible = ref(false);
  const createdToken = ref('');
  const createdPat = ref<UserPat | null>(null);

  const expiryPreview = computed(() => expiresAtFromDays(form.expiryDays));

  onMounted(fetchList);

  async function fetchList() {
    loading.value = true;
    error.value = false;
    try {
      pats.value = await getUserPats();
    } catch {
      error.value = true;
    } finally {
      loading.value = false;
    }
  }

  function patStatus(pat: UserPat): { label: string; type: 'success' | 'warning' | 'info' } {
    if (pat.revokedAt) return { label: t('system.pat.statusRevoked'), type: 'info' };
    if (isExpired(pat)) return { label: t('system.pat.statusExpired'), type: 'warning' };
    return { label: t('system.pat.statusValid'), type: 'success' };
  }

  function scopeLabels(pat: UserPat): string[] {
    const labels: string[] = [];
    if ((pat.scope & 1) !== 0) labels.push(t('system.pat.scopeQuery'));
    if ((pat.scope & 2) !== 0) labels.push(t('system.pat.scopeSemanticMaintain'));
    return labels;
  }

  function isExpired(pat: UserPat): boolean {
    return new Date(pat.expiresAt).getTime() <= Date.now();
  }

  function canRevoke(pat: UserPat): boolean {
    return !pat.revokedAt && !isExpired(pat);
  }

  function handleCreate() {
    form.name = '';
    form.scopes = [1];
    form.expiryDays = 90;
    formRef.value?.clearValidate();
    createDialogVisible.value = true;
  }

  async function submitCreate() {
    if (!formRef.value) return;
    const valid = await formRef.value.validate().catch(() => false);
    if (!valid) return;

    createLoading.value = true;
    try {
      const result = await createUserPat({
        name: form.name.trim(),
        scope: form.scopes.reduce((mask, bit) => mask | bit, 0),
        expiresAt: expiresAtFromDays(form.expiryDays),
      });
      createDialogVisible.value = false;
      createdToken.value = result.token;
      createdPat.value = result.pat;
      createdDialogVisible.value = true;
      await fetchList();
    } finally {
      createLoading.value = false;
    }
  }

  async function handleRevoke(row: UserPat) {
    try {
      await ElMessageBox.confirm(
        t('system.pat.revokeConfirm', { name: row.name }),
        t('common.tip'),
        {
          confirmButtonText: t('system.pat.revoke'),
          cancelButtonText: t('common.cancel'),
          type: 'warning',
        },
      );
      await revokeUserPat(row.id);
      await fetchList();
      ElMessage.success(t('system.pat.revokeSuccess'));
    } catch {
      // 用户取消或错误已由 request 拦截器处理
    }
  }

  async function copyToken() {
    try {
      await navigator.clipboard.writeText(createdToken.value);
      ElMessage.success(t('system.pat.copied'));
    } catch {
      ElMessage.error(t('system.pat.copyFailed'));
    }
  }

  function closeCreatedDialog() {
    createdDialogVisible.value = false;
    createdToken.value = '';
    createdPat.value = null;
  }

  function expiresAtFromDays(days: number): string {
    const date = new Date();
    date.setDate(date.getDate() + days);
    const pad = (value: number) => String(value).padStart(2, '0');
    return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}` + `T23:59:59`;
  }
</script>

<template>
  <div>
    <div class="panel-actions">
      <span class="panel-title">{{ t('system.pat.title') }}</span>
      <el-button type="primary" @click="handleCreate">{{ t('system.pat.create') }}</el-button>
    </div>

    <el-alert
      type="info"
      :closable="false"
      show-icon
      :title="t('system.pat.tipTitle')"
      :description="t('system.pat.tipDescription')"
      class="pat-tip"
    />

    <el-table v-loading="loading" :data="pats" style="width: 100%">
      <el-table-column prop="name" :label="t('system.pat.name')" min-width="140" />
      <el-table-column :label="t('system.pat.tokenPrefix')" min-width="160">
        <template #default="{ row }">
          <code class="token-prefix">{{ row.tokenPrefix }}…</code>
        </template>
      </el-table-column>
      <el-table-column :label="t('system.pat.scope')" min-width="180">
        <template #default="{ row }">
          <el-tag v-for="label in scopeLabels(row)" :key="label" class="scope-tag" size="small">
            {{ label }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column :label="t('common.createdAt')" min-width="170">
        <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
      </el-table-column>
      <el-table-column :label="t('system.pat.expiresAt')" min-width="170">
        <template #default="{ row }">{{ formatDateTime(row.expiresAt) }}</template>
      </el-table-column>
      <el-table-column :label="t('system.pat.lastUsed')" min-width="170">
        <template #default="{ row }">{{ formatDateTime(row.lastUsedAt) }}</template>
      </el-table-column>
      <el-table-column :label="t('common.status')" width="100">
        <template #default="{ row }">
          <el-tag :type="patStatus(row).type">{{ patStatus(row).label }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column :label="t('common.actions')" width="100">
        <template #default="{ row }">
          <el-button v-if="canRevoke(row)" link type="danger" @click="handleRevoke(row)">
            {{ t('system.pat.revoke') }}
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <div v-if="error" class="error-tip">
      {{ t('system.pat.loadFailed') }}
      <el-button type="primary" link @click="fetchList">{{ t('system.pat.clickRetry') }}</el-button>
    </div>

    <el-dialog v-model="createDialogVisible" :title="t('system.pat.createTitle')" width="480px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="auto">
        <el-form-item :label="t('system.pat.name')" prop="name">
          <el-input
            v-model="form.name"
            :placeholder="t('system.pat.namePlaceholder')"
            maxlength="64"
          />
        </el-form-item>
        <el-form-item :label="t('system.pat.scope')" prop="scopes">
          <el-checkbox-group v-model="form.scopes">
            <el-checkbox :value="1">{{ t('system.pat.scopeQuery') }}</el-checkbox>
            <el-checkbox :value="2">{{ t('system.pat.scopeSemanticMaintain') }}</el-checkbox>
          </el-checkbox-group>
        </el-form-item>
        <el-form-item :label="t('system.pat.expiry')" prop="expiryDays">
          <el-radio-group v-model="form.expiryDays">
            <el-radio-button v-for="item in expiryOptions" :key="item.value" :value="item.value">
              {{ item.label }}
            </el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item :label="t('system.pat.expiresAt')">
          <span class="expiry-preview">{{ formatDateTime(expiryPreview) }}</span>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createDialogVisible = false">{{ t('common.cancel') }}</el-button>
        <el-button type="primary" :loading="createLoading" @click="submitCreate">
          {{ t('common.confirm') }}
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="createdDialogVisible"
      :title="t('system.pat.createdTitle')"
      width="560px"
      :close-on-click-modal="false"
      @closed="closeCreatedDialog"
    >
      <el-alert
        type="warning"
        :closable="false"
        show-icon
        :title="t('system.pat.createdTipTitle')"
        :description="t('system.pat.createdTipDescription')"
        class="created-tip"
      />
      <div v-if="createdPat" class="created-meta">
        <div>
          <span class="meta-label">{{ t('system.pat.nameLabel') }}</span>
          {{ createdPat.name }}
        </div>
        <div>
          <span class="meta-label">{{ t('system.pat.scopeLabel') }}</span>
          {{ scopeLabels(createdPat).join(' / ') }}
        </div>
        <div>
          <span class="meta-label">{{ t('system.pat.expiresAtLabel') }}</span>
          {{ formatDateTime(createdPat.expiresAt) }}
        </div>
      </div>
      <div class="token-box">
        <code>{{ createdToken }}</code>
      </div>
      <template #footer>
        <el-button type="primary" @click="copyToken">{{ t('system.pat.copyToken') }}</el-button>
        <el-button @click="closeCreatedDialog">{{ t('system.pat.saved') }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
  .panel-actions {
    display: flex;
    align-items: center;
    justify-content: space-between;
    margin-bottom: 12px;
  }

  .panel-title {
    font-size: 14px;
    font-weight: 600;
    color: var(--app-text-primary);
  }

  .pat-tip {
    margin-bottom: 16px;
  }

  .scope-tag {
    margin-right: 6px;
  }

  .token-prefix {
    padding: 2px 6px;
    border-radius: 4px;
    background: var(--app-bg-hover);
    color: var(--app-text-secondary);
    font-size: 12px;
  }

  .error-tip {
    text-align: center;
    padding: 16px 0;
    color: var(--app-accent);
    font-size: 14px;
  }

  .expiry-preview {
    color: var(--app-text-secondary);
  }

  .created-tip {
    margin-bottom: 16px;
  }

  .created-meta {
    display: grid;
    gap: 6px;
    margin-bottom: 12px;
    color: var(--app-text-secondary);
    font-size: 13px;
  }

  .meta-label {
    color: var(--app-text-muted);
  }

  .token-box {
    padding: 12px;
    border: 1px solid var(--app-border);
    border-radius: 6px;
    background: var(--app-bg-hover);
    word-break: break-all;
  }

  .token-box code {
    font-size: 13px;
    color: var(--app-text-primary);
  }
</style>
