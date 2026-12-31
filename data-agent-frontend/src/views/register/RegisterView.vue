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
  import { useRoute, useRouter } from 'vue-router';
  import { ElMessage, type FormInstance, type FormRules } from 'element-plus';
  import { register } from '@/api/auth';
  import { useI18n } from 'vue-i18n';

  const route = useRoute();
  const router = useRouter();
  const { t } = useI18n();

  const formRef = ref<FormInstance>();
  const loading = ref(false);
  const form = reactive({
    inviteCode: typeof route.query.code === 'string' ? route.query.code : '',
    username: '',
    displayName: '',
    password: '',
    confirmPassword: '',
  });

  const rules = computed<FormRules<typeof form>>(() => ({
    inviteCode: [
      { required: true, message: t('layout.register.inviteCodeRequired'), trigger: 'blur' },
    ],
    username: [{ required: true, message: t('layout.register.usernameRequired'), trigger: 'blur' }],
    displayName: [
      { required: true, message: t('layout.register.displayNameRequired'), trigger: 'blur' },
    ],
    password: [
      { required: true, message: t('layout.register.passwordRequired'), trigger: 'blur' },
      { min: 6, message: t('layout.register.passwordLength'), trigger: 'blur' },
    ],
    confirmPassword: [
      { required: true, message: t('layout.register.confirmPasswordRequired'), trigger: 'blur' },
      {
        validator: (_rule, value, callback) => {
          if (value !== form.password) {
            callback(new Error(t('layout.register.passwordMismatch')));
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
      await register({
        inviteCode: form.inviteCode,
        username: form.username,
        displayName: form.displayName,
        password: form.password,
      });
      ElMessage.success(t('layout.register.success'));
      router.push({ path: '/login', query: { username: form.username } });
    } catch {
      // 请求层统一提示
    } finally {
      loading.value = false;
    }
  }
</script>

<template>
  <div class="login-page">
    <div class="login-card">
      <div class="login-title">Data Agent</div>
      <div class="login-subtitle">{{ t('layout.register.subtitle') }}</div>
      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        size="large"
        label-position="top"
        @submit.prevent="onSubmit"
      >
        <el-form-item :label="t('layout.register.inviteCode')" prop="inviteCode">
          <el-input
            v-model="form.inviteCode"
            :placeholder="t('layout.register.inviteCodePlaceholder')"
            autocomplete="off"
          />
        </el-form-item>
        <el-form-item :label="t('layout.register.username')" prop="username">
          <el-input
            v-model="form.username"
            :placeholder="t('layout.register.usernamePlaceholder')"
            autocomplete="username"
          />
        </el-form-item>
        <el-form-item :label="t('layout.register.displayName')" prop="displayName">
          <el-input
            v-model="form.displayName"
            :placeholder="t('layout.register.displayNamePlaceholder')"
            autocomplete="name"
          />
        </el-form-item>
        <el-form-item :label="t('layout.register.password')" prop="password">
          <el-input
            v-model="form.password"
            type="password"
            show-password
            :placeholder="t('layout.register.passwordPlaceholder')"
            autocomplete="new-password"
          />
        </el-form-item>
        <el-form-item :label="t('layout.register.confirmPassword')" prop="confirmPassword">
          <el-input
            v-model="form.confirmPassword"
            type="password"
            show-password
            :placeholder="t('layout.register.confirmPasswordPlaceholder')"
            autocomplete="new-password"
            @keyup.enter="onSubmit"
          />
        </el-form-item>
        <el-button type="primary" class="login-submit" :loading="loading" @click="onSubmit">
          {{ loading ? t('layout.register.submitting') : t('layout.register.submit') }}
        </el-button>
      </el-form>
      <div class="login-link">
        <el-button link type="primary" @click="router.push('/login')">
          {{ t('layout.register.backToLogin') }}
        </el-button>
      </div>
    </div>
  </div>
</template>

<style scoped>
  .login-page {
    display: flex;
    flex: 1;
    align-items: center;
    justify-content: center;
    min-height: 0;
    padding: 24px 0;
    background-color: var(--app-bg-page);
  }

  .login-card {
    width: 380px;
    padding: 32px;
    background-color: var(--app-bg-card);
    border: 1px solid var(--app-border);
    border-radius: 12px;
    box-shadow: var(--app-shadow-lg);
  }

  .login-title {
    font-size: 22px;
    font-weight: 700;
    color: var(--app-text-primary);
    letter-spacing: -0.5px;
  }

  .login-subtitle {
    margin-top: 4px;
    margin-bottom: 24px;
    font-size: 13px;
    color: var(--app-text-secondary);
  }

  .login-submit {
    width: 100%;
    margin-top: 8px;
  }

  .login-link {
    display: flex;
    justify-content: center;
    margin-top: 12px;
  }
</style>
