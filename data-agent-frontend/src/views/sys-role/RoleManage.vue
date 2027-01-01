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
  import { computed, ref, reactive, onMounted } from 'vue';
  import RoleDataScopeDialog from './RoleDataScopeDialog.vue';
  import RoleCapabilitiesDialog from './RoleCapabilitiesDialog.vue';
  import RoleCapabilityLogDrawer from './RoleCapabilityLogDrawer.vue';
  import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus';
  import * as sysRoleApi from '@/api/sysRole';
  import type { RoleResponse } from '@/api/sysRole';
  import { useUserStore } from '@/stores/user';
  import { formatDateTime } from '@/utils/dateTime';
  import { useI18n } from 'vue-i18n';

  const { t } = useI18n();
  const userStore = useUserStore();
  const canGrant = computed(() => userStore.hasPermission('sys:role:grant'));

  const capabilitiesVisible = ref(false);
  const capabilitiesRoleId = ref<number | null>(null);
  const logVisible = ref(false);
  const logRoleId = ref<number | null>(null);
  const logRoleName = ref('');

  const loading = ref(false);
  const roles = ref<RoleResponse[]>([]);

  async function reload() {
    loading.value = true;
    try {
      roles.value = await sysRoleApi.listRoles();
    } finally {
      loading.value = false;
    }
  }

  // ── Create / Edit dialog ──
  const formVisible = ref(false);
  const editingId = ref<number | null>(null);
  const isEdit = computed(() => editingId.value !== null);
  const formRef = ref<FormInstance>();
  const form = reactive({
    name: '',
    description: '',
    forceSecondFactor: true,
    copyFromRoleId: 0,
  });
  const rules = computed<FormRules<typeof form>>(() => ({
    name: [{ required: true, message: t('system.role.nameRequired'), trigger: 'blur' }],
  }));

  function openCreate() {
    editingId.value = null;
    form.name = '';
    form.description = '';
    form.forceSecondFactor = true;
    form.copyFromRoleId = 0;
    formVisible.value = true;
  }
  function openCopy(role: RoleResponse) {
    editingId.value = null;
    form.name = t('system.role.copyName', { name: role.name });
    form.description = role.description ?? '';
    form.forceSecondFactor = role.forceSecondFactor ?? true;
    form.copyFromRoleId = role.id;
    formVisible.value = true;
  }
  function openEdit(role: RoleResponse) {
    editingId.value = role.id;
    form.name = role.name;
    form.description = role.description;
    form.forceSecondFactor = role.forceSecondFactor ?? true;
    formVisible.value = true;
  }
  async function onSubmitForm() {
    if (!formRef.value) return;
    if (!(await formRef.value.validate().catch(() => false))) return;
    try {
      if (editingId.value != null) {
        await sysRoleApi.updateRole(editingId.value, {
          name: form.name,
          description: form.description,
          forceSecondFactor: form.forceSecondFactor,
        });
        ElMessage.success(t('system.role.updated'));
      } else if (form.copyFromRoleId > 0) {
        await sysRoleApi.copyRole(form.copyFromRoleId, {
          name: form.name,
          description: form.description,
          forceSecondFactor: form.forceSecondFactor,
        });
        ElMessage.success(t('system.role.copySuccess'));
      } else {
        const created = await sysRoleApi.createRole({
          name: form.name,
          description: form.description,
          forceSecondFactor: form.forceSecondFactor,
        });
        ElMessage.success(t('system.role.created'));
        formVisible.value = false;
        await reload();
        if (canGrant.value) {
          capabilitiesRoleId.value = created.id;
          capabilitiesVisible.value = true;
        }
        return;
      }
      formVisible.value = false;
      await reload();
    } catch {
      /* toast handled */
    }
  }

  // ── Delete ──
  async function handleDelete(role: RoleResponse) {
    try {
      const activeInviteCount = await sysRoleApi.getActiveInviteCount(role.id);
      const confirmText =
        activeInviteCount > 0
          ? t('system.role.deleteWithInvitesConfirm', {
              name: role.name,
              count: activeInviteCount,
            })
          : t('system.role.deleteConfirm', { name: role.name });
      await ElMessageBox.confirm(confirmText, t('common.tip'), {
        confirmButtonText:
          activeInviteCount > 0 ? t('system.role.deleteDisableInvites') : t('common.confirm'),
        cancelButtonText: t('common.cancel'),
        type: 'warning',
      });
      await sysRoleApi.deleteRole(role.id, activeInviteCount > 0);
      ElMessage.success(t('system.role.deleted'));
      await reload();
    } catch {
      /* cancel or error */
    }
  }

  const permVisible = ref(false);
  const permRoleId = ref<number | null>(null);
  const permRoleName = ref('');
  function openPermission(role: RoleResponse) {
    permRoleId.value = role.id;
    permRoleName.value = role.name;
    permVisible.value = true;
  }

  function openCapabilityLogs(role: RoleResponse) {
    logRoleId.value = role.id;
    logRoleName.value = role.name;
    logVisible.value = true;
  }

  onMounted(reload);
</script>

<template>
  <div>
    <div class="page-header">
      <h2 class="page-title">{{ t('system.role.title') }}</h2>
    </div>

    <div class="table-actions">
      <el-button v-permission="'sys:role:create'" type="primary" @click="openCreate">
        {{ t('system.role.create') }}
      </el-button>
    </div>

    <el-table v-loading="loading" :data="roles" border stripe style="width: 100%">
      <el-table-column prop="id" label="ID" width="70" align="center" />
      <el-table-column prop="name" :label="t('system.role.name')" min-width="140" />
      <el-table-column
        prop="description"
        :label="t('common.description')"
        min-width="200"
        show-overflow-tooltip
      />
      <el-table-column :label="t('common.createdAt')" width="180" align="center">
        <template #default="{ row }">
          {{ formatDateTime(row.createTime) }}
        </template>
      </el-table-column>
      <el-table-column :label="t('common.actions')" width="580" align="center" fixed="right">
        <template #default="{ row }">
          <div class="role-actions">
            <el-button v-permission="'sys:role:update'" size="small" @click="openEdit(row)">
              {{ t('common.edit') }}
            </el-button>
            <el-button v-permission="'sys:role:grant'" size="small" @click="openCopy(row)">
              {{ t('system.role.copy') }}
            </el-button>
            <el-button
              v-permission="'sys:role:grant'"
              size="small"
              type="primary"
              @click="
                capabilitiesRoleId = row.id;
                capabilitiesVisible = true;
              "
            >
              {{ t('system.role.capabilities') }}
            </el-button>
            <el-button v-permission="'sys:role:grant'" size="small" @click="openPermission(row)">
              {{ t('system.role.dataScope') }}
            </el-button>
            <el-button size="small" @click="openCapabilityLogs(row)">
              {{ t('system.role.changeLog') }}
            </el-button>
            <el-button
              v-permission="'sys:role:delete'"
              size="small"
              type="danger"
              @click="handleDelete(row)"
            >
              {{ t('common.delete') }}
            </el-button>
          </div>
        </template>
      </el-table-column>
    </el-table>

    <RoleCapabilitiesDialog v-model="capabilitiesVisible" :role-id="capabilitiesRoleId" />
    <RoleCapabilityLogDrawer v-model="logVisible" :role-id="logRoleId" :role-name="logRoleName" />
    <!-- Create / Edit dialog -->
    <el-dialog
      v-model="formVisible"
      :title="t(isEdit ? 'system.role.edit' : 'system.role.create')"
      width="460px"
      :close-on-click-modal="false"
    >
      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-width="auto"
        @submit.prevent="onSubmitForm"
      >
        <el-form-item :label="t('common.name')" prop="name">
          <el-input v-model="form.name" :placeholder="t('system.role.namePlaceholder')" />
        </el-form-item>
        <el-form-item :label="t('common.description')">
          <el-input
            v-model="form.description"
            type="textarea"
            :rows="3"
            :placeholder="t('common.optional')"
          />
        </el-form-item>
        <el-form-item :label="t('system.role.forceSecondFactor')">
          <el-switch v-model="form.forceSecondFactor" />
          <span class="form-hint">{{ t('system.role.forceSecondFactorHint') }}</span>
        </el-form-item>
        <el-form-item v-if="!isEdit && canGrant" :label="t('system.role.copyFrom')">
          <el-select v-model="form.copyFromRoleId" style="width: 100%">
            <el-option :value="0" :label="t('system.role.noCopy')" />
            <el-option v-for="role in roles" :key="role.id" :value="role.id" :label="role.name" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="formVisible = false">{{ t('common.cancel') }}</el-button>
        <el-button type="primary" @click="onSubmitForm">{{ t('common.confirm') }}</el-button>
      </template>
    </el-dialog>

    <RoleDataScopeDialog v-model="permVisible" :role-id="permRoleId" :role-name="permRoleName" />
  </div>
</template>

<style scoped>
  .role-actions {
    display: flex;
    flex-wrap: wrap;
    justify-content: center;
    gap: 8px;
  }

  .role-actions :deep(.el-button + .el-button) {
    margin-left: 0;
  }
</style>
