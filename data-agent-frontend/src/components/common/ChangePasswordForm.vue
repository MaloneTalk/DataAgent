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
  import { computed, reactive, ref } from 'vue';
  import { useRouter } from 'vue-router';
  import { ElMessage, type FormInstance, type FormRules } from 'element-plus';
  import { changePassword } from '@/api/auth';
  import { useUserStore } from '@/stores/user';
  import { useI18n } from 'vue-i18n';

  const router = useRouter();
  const userStore = useUserStore();
  const { t } = useI18n();

  const formRef = ref<FormInstance>();
  const loading = ref(false);
  const form = reactive({
    oldPassword: '',
    newPassword: '',
    confirmPassword: '',
  });

  const rules = computed<FormRules<typeof form>>(() => ({
    oldPassword: [
      { required: true, message: t('layout.changePassword.oldPasswordRequired'), trigger: 'blur' },
    ],
    newPassword: [
      { required: true, message: t('layout.changePassword.newPasswordRequired'), trigger: 'blur' },
      { min: 6, message: t('layout.changePassword.passwordLength'), trigger: 'blur' },
    ],
    confirmPassword: [
      {
        required: true,
        message: t('layout.changePassword.confirmPasswordRequired'),
        trigger: 'blur',
      },
      {
        validator: (_rule, value, callback) => {
          if (value !== form.newPassword) {
            callback(new Error(t('layout.changePassword.passwordMismatch')));
            return;
          }
          callback();
        },
        trigger: 'blur',
      },
    ],
  }));

  async function onSubmit() {
    if (!formRef.value || loading.value) return;
    const valid = await formRef.value.validate().catch(() => false);
    if (!valid) return;
    loading.value = true;
    try {
      await changePassword({
        oldPassword: form.oldPassword,
        newPassword: form.newPassword,
      });
      ElMessage.success(t('layout.changePassword.success'));
      userStore.logout();
      await router.replace('/login');
    } catch {
      // 请求层统一提示
    } finally {
      loading.value = false;
    }
  }
</script>

<template>
  <el-form
    ref="formRef"
    :model="form"
    :rules="rules"
    size="large"
    label-position="top"
    @submit.prevent="onSubmit"
  >
    <el-form-item :label="t('layout.changePassword.oldPassword')" prop="oldPassword">
      <el-input
        v-model="form.oldPassword"
        type="password"
        show-password
        :placeholder="t('layout.changePassword.oldPasswordPlaceholder')"
        autocomplete="current-password"
      />
    </el-form-item>
    <el-form-item :label="t('layout.changePassword.newPassword')" prop="newPassword">
      <el-input
        v-model="form.newPassword"
        type="password"
        show-password
        :placeholder="t('layout.changePassword.newPasswordPlaceholder')"
        autocomplete="new-password"
      />
    </el-form-item>
    <el-form-item :label="t('layout.changePassword.confirmPassword')" prop="confirmPassword">
      <el-input
        v-model="form.confirmPassword"
        type="password"
        show-password
        :placeholder="t('layout.changePassword.confirmPasswordPlaceholder')"
        autocomplete="new-password"
        @keyup.enter="onSubmit"
      />
    </el-form-item>
    <el-button type="primary" class="password-submit" :loading="loading" @click="onSubmit">
      {{ loading ? t('layout.changePassword.submitting') : t('layout.changePassword.submit') }}
    </el-button>
  </el-form>
</template>

<style scoped>
  .password-submit {
    width: 100%;
    margin-top: 8px;
  }
</style>
