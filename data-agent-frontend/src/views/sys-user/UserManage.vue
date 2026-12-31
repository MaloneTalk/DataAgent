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
 * limitations under the License.
 -->

<script setup lang="ts">
  import { computed, onMounted, reactive, ref } from 'vue';
  import { toRefs } from 'vue';
  import { usePagedList } from '@/composables/usePagedList';
  import { ElMessage, ElMessageBox } from 'element-plus';
  import * as sysUserApi from '@/api/sysUser';
  import { listRoles, type RoleResponse } from '@/api/sysRole';
  import type { UserResponse } from '@/api/sysUser';
  import { useUserStore } from '@/stores/user';
  import { formatDateTime } from '@/utils/dateTime';
  import { useI18n } from 'vue-i18n';
  import UserFormDialog from './components/UserFormDialog.vue';
  import UserRoleDialog from './components/UserRoleDialog.vue';
  import UserPasswordDialog from './components/UserPasswordDialog.vue';
  import UserBatchCreateDialog from './components/UserBatchCreateDialog.vue';

  const { t } = useI18n();
  const userStore = useUserStore();

  const roleOptions = ref<RoleResponse[]>([]);
  const filters = reactive<{ status: number | null | undefined }>({ status: null });
  const selectedRows = ref<UserResponse[]>([]);
  const batchUpdating = ref(false);
  const tableRef = ref<{ clearSelection: () => void }>();

  const selectedToEnable = computed(() => selectedRows.value.filter(user => user.status !== 1));
  const selectedToDisable = computed(() => selectedRows.value.filter(user => user.status !== 0));

  function roleName(roleId: number) {
    if (roleId === 0) return t('system.user.unassigned');
    return roleOptions.value.find(r => r.id === roleId)?.name || String(roleId);
  }

  const {
    rows: users,
    loading,
    page: pagination,
    loadPage: reload,
    handlePageChange,
    handleSizeChange,
  } = usePagedList<UserResponse>(pagination =>
    sysUserApi.listUsers({
      ...pagination,
      status: typeof filters.status === 'number' ? filters.status : undefined,
    }),
  );
  const { page, pageSize, total } = toRefs(pagination);

  const formDialogRef = ref<InstanceType<typeof UserFormDialog>>();
  const roleDialogRef = ref<InstanceType<typeof UserRoleDialog>>();
  const passwordDialogRef = ref<InstanceType<typeof UserPasswordDialog>>();
  const batchDialogRef = ref<InstanceType<typeof UserBatchCreateDialog>>();

  async function onStatusFilterChange() {
    page.value = 1;
    tableRef.value?.clearSelection();
    selectedRows.value = [];
    await reload();
  }

  function onSelectionChange(rows: UserResponse[]) {
    selectedRows.value = rows;
  }

  async function onBatchStatus(status: 0 | 1) {
    const target = status === 1 ? selectedToEnable.value : selectedToDisable.value;
    if (!target.length || batchUpdating.value) return;
    const ids = target.map(user => user.id);
    const action = status === 1 ? t('common.enabled') : t('common.disabled');
    try {
      await ElMessageBox.confirm(
        t('system.user.batchStatusConfirm', { action, count: ids.length }),
        t('system.user.actionConfirm'),
        {
          confirmButtonText: t('common.confirm'),
          cancelButtonText: t('common.cancel'),
          type: 'warning',
        },
      );
    } catch {
      return;
    }
    batchUpdating.value = true;
    try {
      const updated = await sysUserApi.batchUpdateStatus(ids, status);
      ElMessage.success(t('system.user.batchStatusSuccess', { action, count: updated }));
      tableRef.value?.clearSelection();
      selectedRows.value = [];
      await reload();
    } catch {
      // 请求层已 toast
    } finally {
      batchUpdating.value = false;
    }
  }

  async function onToggleLocalLogin(user: UserResponse) {
    const nextEnabled = !user.localLoginEnabled;
    const action = nextEnabled
      ? t('system.user.enableLocalLogin')
      : t('system.user.disableLocalLogin');
    try {
      await ElMessageBox.confirm(
        t('system.user.toggleLocalLoginConfirm', { action, name: user.displayName }),
        t('system.user.actionConfirm'),
        {
          confirmButtonText: t('common.confirm'),
          cancelButtonText: t('common.cancel'),
          type: 'warning',
        },
      );
      await sysUserApi.updateLocalLogin(user.id, nextEnabled);
      ElMessage.success(t('system.user.toggleLocalLoginSuccess', { action }));
      await reload();
    } catch {
      // cancel or error
    }
  }

  // ── Status toggle ──
  async function onToggleStatus(user: UserResponse) {
    const newStatus = user.status === 1 ? 0 : 1;
    const action = newStatus === 1 ? t('common.enabled') : t('common.disabled');
    try {
      await ElMessageBox.confirm(
        t('system.user.toggleConfirm', { action, name: user.displayName }),
        t('system.user.actionConfirm'),
        {
          confirmButtonText: t('common.confirm'),
          cancelButtonText: t('common.cancel'),
          type: 'warning',
        },
      );
      await sysUserApi.updateStatus(user.id, newStatus);
      ElMessage.success(t('system.user.toggleSuccess', { action }));
      await reload();
    } catch {
      // cancel or error
    }
  }

  onMounted(() => {
    reload();
    if (!userStore.hasPermission(['sys:role:read', 'sys:user:assign-role'])) return;
    listRoles()
      .then(list => {
        roleOptions.value = list;
      })
      .catch(() => {});
  });
</script>

<template>
  <div>
    <div class="page-header">
      <h2 class="page-title">{{ t('system.user.title') }}</h2>
    </div>

    <div class="table-actions">
      <el-select
        v-model="filters.status"
        clearable
        :placeholder="t('system.user.filterStatus')"
        style="width: 140px"
        @change="onStatusFilterChange"
      >
        <el-option :value="1" :label="t('common.enabled')" />
        <el-option :value="0" :label="t('common.disabled')" />
      </el-select>
      <el-button
        v-permission="'sys:user:set-status'"
        :disabled="!selectedToEnable.length || batchUpdating"
        @click="onBatchStatus(1)"
      >
        {{ t('system.user.batchEnable') }}
      </el-button>
      <el-button
        v-permission="'sys:user:set-status'"
        :disabled="!selectedToDisable.length || batchUpdating"
        @click="onBatchStatus(0)"
      >
        {{ t('system.user.batchDisable') }}
      </el-button>
      <el-button
        v-permission="'sys:user:create'"
        type="primary"
        @click="formDialogRef?.openCreate()"
      >
        {{ t('system.user.create') }}
      </el-button>
      <el-button v-permission="'sys:user:create'" @click="batchDialogRef?.openCreate()">
        {{ t('system.user.batchCreate') }}
      </el-button>
    </div>

    <el-table
      ref="tableRef"
      v-loading="loading"
      :data="users"
      border
      stripe
      style="width: 100%"
      @selection-change="onSelectionChange"
    >
      <el-table-column type="selection" width="48" align="center" />
      <el-table-column prop="id" label="ID" width="70" align="center" />
      <el-table-column prop="username" :label="t('system.user.username')" min-width="120" />
      <el-table-column prop="displayName" :label="t('system.user.displayName')" min-width="120" />
      <el-table-column :label="t('system.user.role')" width="130" align="center">
        <template #default="{ row }">
          <el-tag v-if="row.superAdmin" type="danger" size="small">
            {{ t('system.user.superAdmin') }}
          </el-tag>
          <el-tag v-else :type="row.roleId === 1 ? '' : 'info'" size="small">
            {{ roleName(row.roleId) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column :label="t('common.status')" width="100" align="center">
        <template #default="{ row }">
          <el-tag :type="row.status === 1 ? 'success' : 'danger'" size="small">
            {{ row.status === 1 ? t('common.enabled') : t('common.disabled') }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column :label="t('system.user.localLogin')" width="110" align="center">
        <template #default="{ row }">
          <el-tag :type="row.localLoginEnabled ? 'success' : 'info'" size="small">
            {{
              row.localLoginEnabled
                ? t('system.user.localLoginEnabled')
                : t('system.user.localLoginDisabled')
            }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column :label="t('common.createdAt')" width="180" align="center">
        <template #default="{ row }">
          {{ formatDateTime(row.createTime) }}
        </template>
      </el-table-column>
      <el-table-column :label="t('common.actions')" width="520" align="center" fixed="right">
        <template #default="{ row }">
          <el-button
            v-permission="'sys:user:update'"
            size="small"
            @click="formDialogRef?.openEdit(row)"
          >
            {{ t('system.user.editProfile') }}
          </el-button>
          <el-button
            v-permission="'sys:user:assign-role'"
            size="small"
            @click="roleDialogRef?.openAssignRole(row)"
          >
            {{ t('system.user.assignRole') }}
          </el-button>
          <el-button
            v-permission="'sys:user:reset-password'"
            size="small"
            @click="passwordDialogRef?.openResetPwd(row)"
          >
            {{ t('system.user.resetPassword') }}
          </el-button>
          <el-button
            v-permission="'sys:user:set-status'"
            size="small"
            :type="row.status === 1 ? 'warning' : 'success'"
            @click="onToggleStatus(row)"
          >
            {{ row.status === 1 ? t('common.disabled') : t('common.enabled') }}
          </el-button>
          <el-button v-permission="'sys:user:update'" size="small" @click="onToggleLocalLogin(row)">
            {{
              row.localLoginEnabled
                ? t('system.user.disableLocalLogin')
                : t('system.user.enableLocalLogin')
            }}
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

    <UserFormDialog ref="formDialogRef" :role-options="roleOptions" @saved="reload" />
    <UserRoleDialog ref="roleDialogRef" :role-options="roleOptions" @saved="reload" />
    <UserPasswordDialog ref="passwordDialogRef" />
    <UserBatchCreateDialog ref="batchDialogRef" :role-options="roleOptions" @saved="reload" />
  </div>
</template>
