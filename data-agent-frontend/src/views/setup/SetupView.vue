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
  import { useRouter } from 'vue-router';
  import { ElMessage, type FormInstance, type FormRules } from 'element-plus';
  import { fetchSetupStatus, setupInitialAdmin } from '@/api/auth';
  import { useI18n } from 'vue-i18n';

  const router = useRouter();
  const { t } = useI18n();

  const formRef = ref<FormInstance>();
  const loading = ref(false);
  const form = reactive({
    username: '',
    displayName: '',
    password: '',
    confirmPassword: '',
  });

  const rules = computed<FormRules<typeof form>>(() => ({
    username: [{ required: true, message: t('layout.setup.usernameRequired'), trigger: 'blur' }],
    displayName: [
      { required: true, message: t('layout.setup.displayNameRequired'), trigger: 'blur' },
    ],
    password: [
      { required: true, message: t('layout.setup.passwordRequired'), trigger: 'blur' },
      { min: 6, message: t('layout.setup.passwordLength'), trigger: 'blur' },
    ],
    confirmPassword: [
      { required: true, message: t('layout.setup.confirmPasswordRequired'), trigger: 'blur' },
      {
        validator: (_rule, value, callback) => {
          if (value !== form.password) {
            callback(new Error(t('layout.setup.passwordMismatch')));
            return;
          }
          callback();
        },
        trigger: 'blur',
      },
    ],
  }));

  onMounted(async () => {
    try {
      const status = await fetchSetupStatus();
      if (status.initialized) {
        await router.replace('/login');
      }
    } catch {
      // 状态查询失败时保留当前页面，由请求层提示错误。
    }
  });

  async function onSubmit() {
    if (!formRef.value || loading.value) return;
    const valid = await formRef.value.validate().catch(() => false);
    if (!valid) return;
    loading.value = true;
    try {
      await setupInitialAdmin({
        username: form.username,
        displayName: form.displayName,
        password: form.password,
      });
      ElMessage.success(t('layout.setup.success'));
      await router.push({ path: '/login', query: { username: form.username } });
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
      <div class="login-subtitle">{{ t('layout.setup.subtitle') }}</div>
      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        size="large"
        label-position="top"
        @submit.prevent="onSubmit"
      >
        <el-form-item :label="t('layout.setup.username')" prop="username">
          <el-input
            v-model="form.username"
            :placeholder="t('layout.setup.usernamePlaceholder')"
            autocomplete="username"
          />
        </el-form-item>
        <el-form-item :label="t('layout.setup.displayName')" prop="displayName">
          <el-input
            v-model="form.displayName"
            :placeholder="t('layout.setup.displayNamePlaceholder')"
            autocomplete="name"
          />
        </el-form-item>
        <el-form-item :label="t('layout.setup.password')" prop="password">
          <el-input
            v-model="form.password"
            type="password"
            show-password
            :placeholder="t('layout.setup.passwordPlaceholder')"
            autocomplete="new-password"
          />
        </el-form-item>
        <el-form-item :label="t('layout.setup.confirmPassword')" prop="confirmPassword">
          <el-input
            v-model="form.confirmPassword"
            type="password"
            show-password
            :placeholder="t('layout.setup.confirmPasswordPlaceholder')"
            autocomplete="new-password"
            @keyup.enter="onSubmit"
          />
        </el-form-item>
        <el-button type="primary" class="login-submit" :loading="loading" @click="onSubmit">
          {{ loading ? t('layout.setup.submitting') : t('layout.setup.submit') }}
        </el-button>
      </el-form>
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
</style>
