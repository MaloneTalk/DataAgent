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
  import { computed, nextTick, reactive, ref } from 'vue';
  import { ElMessage, type FormInstance, type FormRules } from 'element-plus';
  import * as sysUserApi from '@/api/sysUser';
  import type { UserResponse } from '@/api/sysUser';
  import { useUserStore } from '@/stores/user';
  import type { RoleResponse } from '@/api/sysRole';
  import { useI18n } from 'vue-i18n';

  defineProps<{ roleOptions: RoleResponse[] }>();
  const emit = defineEmits<{ saved: [] }>();
  const { t } = useI18n();
  const userStore = useUserStore();

  // ── Create / Edit dialog ──
  const formVisible = ref(false);
  const formSaving = ref(false);
  const editingId = ref<number | null>(null);
  const isEdit = computed(() => editingId.value !== null);
  const formTitle = computed(() => t(isEdit.value ? 'system.user.edit' : 'system.user.create'));
  const formRef = ref<FormInstance>();
  const form = reactive({ username: '', password: '', displayName: '', roleId: 0 });

  const createRules = computed<FormRules<typeof form>>(() => ({
    username: [{ required: true, message: t('system.user.usernameRequired'), trigger: 'blur' }],
    password: [
      { required: true, message: t('system.user.passwordRequired'), trigger: 'blur' },
      { min: 6, max: 64, message: t('system.user.passwordLength'), trigger: 'blur' },
    ],
    displayName: [
      { required: true, message: t('system.user.displayNameRequired'), trigger: 'blur' },
    ],
  }));

  const editRules = computed<FormRules<{ displayName: string }>>(() => ({
    displayName: [
      { required: true, message: t('system.user.displayNameRequired'), trigger: 'blur' },
    ],
  }));

  function openCreate() {
    editingId.value = null;
    form.username = '';
    form.password = '';
    form.displayName = '';
    form.roleId = 0;
    formVisible.value = true;
    nextTick(() => formRef.value?.clearValidate());
  }

  function openEdit(user: UserResponse) {
    editingId.value = user.id;
    form.username = user.username;
    form.displayName = user.displayName;
    formVisible.value = true;
    nextTick(() => formRef.value?.clearValidate());
  }

  async function onSubmitForm() {
    if (!formRef.value || formSaving.value) return;
    if (!userStore.hasPermission(isEdit.value ? 'sys:user:update' : 'sys:user:create')) return;
    formSaving.value = true;
    try {
      const valid = await formRef.value.validate().catch(() => false);
      if (!valid) return;
      if (editingId.value != null) {
        await sysUserApi.updateUser(editingId.value, { displayName: form.displayName });
        ElMessage.success(t('system.user.profileSaved'));
      } else {
        await sysUserApi.createUser({ ...form });
        ElMessage.success(t('system.user.created'));
      }
      formVisible.value = false;
      emit('saved');
    } catch {
      // 请求层已 toast
    } finally {
      formSaving.value = false;
    }
  }

  defineExpose({ openCreate, openEdit });
</script>

<template>
  <el-dialog
    v-model="formVisible"
    :title="formTitle"
    width="460px"
    :close-on-click-modal="false"
    :close-on-press-escape="!formSaving"
    :show-close="!formSaving"
  >
    <el-form
      ref="formRef"
      :model="form"
      :rules="isEdit ? editRules : createRules"
      :disabled="formSaving"
      label-width="auto"
      @submit.prevent="onSubmitForm"
    >
      <el-form-item :label="t('system.user.username')" prop="username">
        <el-input
          v-model="form.username"
          :disabled="isEdit"
          :placeholder="t('system.user.usernamePlaceholder')"
        />
      </el-form-item>
      <el-form-item v-if="!isEdit" :label="t('system.user.password')" prop="password">
        <el-input
          v-model="form.password"
          type="password"
          show-password
          :placeholder="t('system.user.passwordPlaceholder')"
        />
      </el-form-item>
      <el-form-item :label="t('system.user.displayName')" prop="displayName">
        <el-input
          v-model="form.displayName"
          :placeholder="t('system.user.displayNamePlaceholder')"
        />
      </el-form-item>
      <el-form-item v-if="!isEdit" :label="t('system.user.role')">
        <el-select
          :disabled="!userStore.hasPermission('sys:user:assign-role')"
          v-model="form.roleId"
          :placeholder="t('system.user.rolePlaceholder')"
          style="width: 100%"
        >
          <el-option :value="0" :label="t('system.user.unassigned')" />
          <el-option v-for="r in roleOptions" :key="r.id" :value="r.id" :label="r.name" />
        </el-select>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button :disabled="formSaving" @click="formVisible = false">
        {{ t('common.cancel') }}
      </el-button>
      <el-button type="primary" :loading="formSaving" @click="onSubmitForm">
        {{ isEdit ? t('system.user.saveProfile') : t('system.user.createUser') }}
      </el-button>
    </template>
  </el-dialog>
</template>
