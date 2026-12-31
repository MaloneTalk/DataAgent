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
  import { computed, onMounted, reactive, ref, toRefs } from 'vue';
  import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus';
  import { usePagedList } from '@/composables/usePagedList';
  import * as inviteApi from '@/api/sysInvite';
  import type { InviteCodeResponse } from '@/api/sysInvite';
  import * as sysRoleApi from '@/api/sysRole';
  import type { RoleResponse } from '@/api/sysRole';
  import { useUserStore } from '@/stores/user';
  import { formatDateTime } from '@/utils/dateTime';
  import { useI18n } from 'vue-i18n';

  const { t } = useI18n();
  const userStore = useUserStore();
  const canManage = computed(() => userStore.hasPermission('sys:invite:manage'));

  const roleOptions = ref<RoleResponse[]>([]);
  const filters = reactive<{
    roleId: number | null | undefined;
    status: number | null | undefined;
  }>({
    roleId: null,
    status: null,
  });

  const {
    rows: invites,
    loading,
    page: pagination,
    loadPage: reload,
    handlePageChange,
    handleSizeChange,
  } = usePagedList<InviteCodeResponse>(pagination =>
    inviteApi.listInviteCodes({
      ...pagination,
      roleId: typeof filters.roleId === 'number' ? filters.roleId : undefined,
      status: typeof filters.status === 'number' ? filters.status : undefined,
    }),
  );
  const { page, pageSize, total } = toRefs(pagination);

  const createVisible = ref(false);
  const createSaving = ref(false);
  const createFormRef = ref<FormInstance>();
  const createForm = reactive<{
    roleId: number | null;
    maxUses: number;
    expiryDays: number;
  }>({ roleId: null, maxUses: 1, expiryDays: 90 });

  const expiryOptions = computed(() => [
    { value: 30, label: t('system.invite.expiryDays', { days: 30 }) },
    { value: 90, label: t('system.invite.expiryDays', { days: 90 }) },
    { value: 180, label: t('system.invite.expiryDays', { days: 180 }) },
    { value: 365, label: t('system.invite.expiryDays', { days: 365 }) },
    { value: 0, label: t('system.invite.neverExpires') },
  ]);

  const createRules = computed<FormRules<typeof createForm>>(() => ({
    roleId: [{ required: true, message: t('system.invite.roleRequired'), trigger: 'change' }],
    expiryDays: [{ required: true, message: t('system.invite.expiryRequired'), trigger: 'change' }],
  }));

  function openCreate() {
    createForm.roleId = null;
    createForm.maxUses = 1;
    createForm.expiryDays = 90;
    createVisible.value = true;
    createFormRef.value?.clearValidate();
  }

  async function submitCreate() {
    if (!createFormRef.value || createSaving.value) return;
    const valid = await createFormRef.value.validate().catch(() => false);
    if (!valid || createForm.roleId == null) return;
    createSaving.value = true;
    try {
      await inviteApi.createInviteCode({
        roleId: createForm.roleId,
        maxUses: createForm.maxUses ?? 0,
        expiryDays: createForm.expiryDays,
      });
      ElMessage.success(t('system.invite.created'));
      createVisible.value = false;
      await reload();
    } catch {
      // 请求层统一提示
    } finally {
      createSaving.value = false;
    }
  }

  function roleName(row: InviteCodeResponse) {
    return row.roleName || t('system.invite.roleDeleted', { id: row.roleId });
  }

  function isExpired(row: InviteCodeResponse) {
    return row.expireTime != null && new Date(row.expireTime).getTime() <= Date.now();
  }

  async function toggleStatus(row: InviteCodeResponse) {
    const nextStatus = row.status === 1 ? 0 : 1;
    const action = nextStatus === 1 ? t('common.enabled') : t('common.disabled');
    try {
      await ElMessageBox.confirm(
        t(
          nextStatus === 1
            ? 'system.invite.toggleEnableConfirm'
            : 'system.invite.toggleDisableConfirm',
        ),
        t('common.tip'),
        {
          confirmButtonText: t('common.confirm'),
          cancelButtonText: t('common.cancel'),
          type: 'warning',
        },
      );
      await inviteApi.updateInviteCodeStatus(row.id, nextStatus);
      ElMessage.success(t('system.invite.toggleSuccess', { action }));
      await reload();
    } catch {
      // 取消或请求层已提示
    }
  }

  async function copyText(text: string, successMessage: string) {
    try {
      await navigator.clipboard.writeText(text);
      ElMessage.success(successMessage);
    } catch {
      ElMessage.error(t('system.invite.copyFailed'));
    }
  }

  function copyCode(row: InviteCodeResponse) {
    void copyText(row.code, t('system.invite.copied'));
  }

  function copyRegisterLink(row: InviteCodeResponse) {
    const link = `${window.location.origin}/register?code=${encodeURIComponent(row.code)}`;
    void copyText(link, t('system.invite.linkCopied'));
  }

  async function search() {
    pagination.page = 1;
    await reload();
  }

  onMounted(async () => {
    await reload();
    if (!userStore.hasPermission(['sys:role:read', 'sys:user:assign-role'])) return;
    try {
      roleOptions.value = await sysRoleApi.listRoles();
    } catch {
      roleOptions.value = [];
    }
  });
</script>

<template>
  <div>
    <div class="page-header">
      <h2 class="page-title">{{ t('system.invite.title') }}</h2>
    </div>

    <div class="table-actions invite-toolbar">
      <el-select
        v-model="filters.roleId"
        clearable
        :placeholder="t('system.invite.filterRole')"
        style="width: 180px"
        @change="search"
      >
        <el-option v-for="r in roleOptions" :key="r.id" :label="r.name" :value="r.id" />
      </el-select>
      <el-select
        v-model="filters.status"
        clearable
        :placeholder="t('system.invite.filterStatus')"
        style="width: 140px"
        @change="search"
      >
        <el-option :value="1" :label="t('common.enabled')" />
        <el-option :value="0" :label="t('common.disabled')" />
      </el-select>
      <el-button v-permission="'sys:invite:manage'" type="primary" @click="openCreate">
        {{ t('system.invite.create') }}
      </el-button>
    </div>

    <el-table v-loading="loading" :data="invites" border stripe style="width: 100%">
      <el-table-column prop="id" label="ID" width="70" align="center" />
      <el-table-column :label="t('system.invite.code')" min-width="200">
        <template #default="{ row }">
          <code>{{ row.code }}</code>
        </template>
      </el-table-column>
      <el-table-column :label="t('system.invite.role')" min-width="130">
        <template #default="{ row }">{{ roleName(row) }}</template>
      </el-table-column>
      <el-table-column :label="t('system.invite.usedCount')" width="120" align="center">
        <template #default="{ row }">
          {{ row.usedCount }} / {{ row.maxUses === 0 ? t('system.invite.unlimited') : row.maxUses }}
        </template>
      </el-table-column>
      <el-table-column :label="t('system.invite.expireTime')" width="180" align="center">
        <template #default="{ row }">
          {{ row.expireTime ? formatDateTime(row.expireTime) : t('system.invite.neverExpires') }}
        </template>
      </el-table-column>
      <el-table-column :label="t('common.status')" width="120" align="center">
        <template #default="{ row }">
          <el-tag v-if="row.status !== 1" type="danger" size="small">
            {{ t('common.disabled') }}
          </el-tag>
          <el-tag v-else-if="isExpired(row)" type="warning" size="small">
            {{ t('system.invite.expired') }}
          </el-tag>
          <el-tag v-else type="success" size="small">{{ t('common.enabled') }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column :label="t('common.createdAt')" width="180" align="center">
        <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
      </el-table-column>
      <el-table-column :label="t('common.actions')" width="320" align="center" fixed="right">
        <template #default="{ row }">
          <el-button size="small" @click="copyCode(row)">
            {{ t('common.copy') }}
          </el-button>
          <el-button size="small" @click="copyRegisterLink(row)">
            {{ t('system.invite.copyLink') }}
          </el-button>
          <el-button
            v-if="canManage"
            size="small"
            :type="row.status === 1 ? 'warning' : 'success'"
            @click="toggleStatus(row)"
          >
            {{ row.status === 1 ? t('common.disabled') : t('common.enabled') }}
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

    <el-dialog
      v-model="createVisible"
      :title="t('system.invite.create')"
      width="600px"
      :close-on-click-modal="false"
      :close-on-press-escape="!createSaving"
      :show-close="!createSaving"
    >
      <el-form
        ref="createFormRef"
        :model="createForm"
        :rules="createRules"
        :disabled="createSaving"
        label-width="auto"
        @submit.prevent="submitCreate"
      >
        <el-form-item :label="t('system.invite.role')" prop="roleId">
          <el-select
            v-model="createForm.roleId"
            :placeholder="t('system.invite.rolePlaceholder')"
            style="width: 100%"
          >
            <el-option v-for="r in roleOptions" :key="r.id" :label="r.name" :value="r.id" />
          </el-select>
        </el-form-item>
        <el-form-item :label="t('system.invite.maxUses')">
          <el-input-number v-model="createForm.maxUses" :min="0" :step="1" />
          <span class="hint">{{ t('system.invite.maxUsesHint') }}</span>
        </el-form-item>
        <el-form-item :label="t('system.invite.expiry')" prop="expiryDays">
          <el-radio-group v-model="createForm.expiryDays" class="expiry-radio">
            <el-radio-button v-for="item in expiryOptions" :key="item.value" :value="item.value">
              {{ item.label }}
            </el-radio-button>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button :disabled="createSaving" @click="createVisible = false">
          {{ t('common.cancel') }}
        </el-button>
        <el-button type="primary" :loading="createSaving" @click="submitCreate">
          {{ t('common.confirm') }}
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
  .invite-toolbar {
    display: flex;
    flex-wrap: wrap;
    gap: 8px;
    align-items: center;
  }

  .hint {
    margin-left: 8px;
    font-size: 12px;
    color: var(--app-text-secondary);
  }

  .expiry-radio {
    flex-wrap: nowrap;
  }
</style>
