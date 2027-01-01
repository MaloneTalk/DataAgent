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
  import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue';
  import { useRoute, useRouter } from 'vue-router';
  import { ElMessage, type FormInstance, type FormRules } from 'element-plus';
  import {
    fetchSetupStatus,
    fetchThirdPartyProviders,
    thirdPartyLoginUrl,
    type ThirdPartyProvider,
  } from '@/api/auth';
  import { ApiError } from '@/api/request';
  import { useUserStore } from '@/stores/user';
  import { useI18n } from 'vue-i18n';

  const route = useRoute();
  const router = useRouter();
  const userStore = useUserStore();
  const { t } = useI18n();

  const formRef = ref<FormInstance>();
  const loading = ref(false);
  const form = reactive({
    username: typeof route.query.username === 'string' ? route.query.username : '',
    password: '',
  });
  const errorMessage = ref('');
  const lockedSeconds = ref(0);
  const thirdPartyProviders = ref<ThirdPartyProvider[]>([]);
  const viewMode = ref<'password' | 'third-party'>('password');
  let countdownTimer: number | undefined;

  interface LoginAttemptDetails {
    remainingAttempts?: number;
    retryAfterSeconds?: number;
  }

  const displayMessage = computed(() => {
    if (lockedSeconds.value > 0) {
      return t('layout.login.lockedCountdown', { seconds: lockedSeconds.value });
    }
    return errorMessage.value;
  });

  function clearCountdown() {
    if (countdownTimer !== undefined) {
      window.clearInterval(countdownTimer);
      countdownTimer = undefined;
    }
  }

  function startCountdown(seconds: number) {
    clearCountdown();
    lockedSeconds.value = Math.max(0, Math.ceil(seconds));
    if (lockedSeconds.value <= 0) return;
    countdownTimer = window.setInterval(() => {
      lockedSeconds.value -= 1;
      if (lockedSeconds.value <= 0) {
        lockedSeconds.value = 0;
        clearCountdown();
      }
    }, 1000);
  }

  onBeforeUnmount(clearCountdown);

  const rules = computed<FormRules<typeof form>>(() => ({
    username: [{ required: true, message: t('layout.login.usernameRequired'), trigger: 'blur' }],
    password: [{ required: true, message: t('layout.login.passwordRequired'), trigger: 'blur' }],
  }));

  onMounted(async () => {
    try {
      const status = await fetchSetupStatus();
      if (!status.initialized) {
        await router.replace('/setup');
        return;
      }
    } catch {
      // 状态查询失败时保留登录页，由请求层提示错误。
    }
    try {
      thirdPartyProviders.value = await fetchThirdPartyProviders();
    } catch {
      // 第三方平台列表加载失败不影响本地账号登录。
    }
  });

  function openThirdPartyLogin() {
    errorMessage.value = '';
    viewMode.value = 'third-party';
  }

  function backToPasswordLogin() {
    viewMode.value = 'password';
  }

  function loginWithThirdParty(provider: ThirdPartyProvider) {
    window.location.href = thirdPartyLoginUrl(provider.provider);
  }

  function onProviderIconError(provider: ThirdPartyProvider) {
    provider.iconUrl = '';
  }

  async function onSubmit() {
    if (!formRef.value || lockedSeconds.value > 0) return;
    const valid = await formRef.value.validate().catch(() => false);
    if (!valid) return;
    loading.value = true;
    errorMessage.value = '';
    try {
      const result = await userStore.login({ username: form.username, password: form.password });
      clearCountdown();
      ElMessage.success(t('layout.login.success'));
      if (result.user.mustChangePassword) {
        await router.replace('/change-password');
      } else {
        const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '';
        await router.push(redirect.startsWith('/') ? redirect : '/chat');
      }
    } catch (error) {
      if (error instanceof ApiError) {
        const details = (error.details ?? {}) as LoginAttemptDetails;
        const retryAfterSeconds = Number(details.retryAfterSeconds ?? 0);
        const remainingAttempts = Number(details.remainingAttempts ?? 0);
        if (retryAfterSeconds > 0) {
          startCountdown(retryAfterSeconds);
        } else if (error.errorCode === 'INVALID_CREDENTIALS' && remainingAttempts > 0) {
          errorMessage.value = t('layout.login.attemptsRemaining', {
            count: remainingAttempts,
          });
        } else {
          errorMessage.value = error.message;
        }
      } else {
        errorMessage.value = t('layout.login.failed');
      }
    } finally {
      loading.value = false;
    }
  }
</script>

<template>
  <div class="login-page">
    <div class="login-card">
      <div class="login-title">Data Agent</div>
      <div class="login-subtitle">{{ t('layout.login.subtitle') }}</div>
      <template v-if="viewMode === 'password'">
        <el-alert
          v-if="displayMessage"
          :title="displayMessage"
          type="error"
          :closable="false"
          show-icon
          class="login-alert"
        />
        <el-form
          ref="formRef"
          :model="form"
          :rules="rules"
          size="large"
          label-position="top"
          @submit.prevent="onSubmit"
        >
          <el-form-item :label="t('layout.login.username')" prop="username">
            <el-input
              v-model="form.username"
              :placeholder="t('layout.login.usernamePlaceholder')"
              autocomplete="username"
              @keyup.enter="onSubmit"
            />
          </el-form-item>
          <el-form-item :label="t('layout.login.password')" prop="password">
            <el-input
              v-model="form.password"
              type="password"
              show-password
              :placeholder="t('layout.login.passwordPlaceholder')"
              autocomplete="current-password"
              @keyup.enter="onSubmit"
            />
          </el-form-item>
          <el-button
            type="primary"
            class="login-submit"
            size="large"
            :loading="loading"
            :disabled="lockedSeconds > 0"
            @click="onSubmit"
          >
            {{ loading ? t('layout.login.submitting') : t('layout.login.submit') }}
          </el-button>
        </el-form>
        <div class="login-actions">
          <el-button class="login-secondary" size="large" @click="router.push('/register')">
            {{ t('layout.login.registerLink') }}
          </el-button>
          <el-button
            v-if="thirdPartyProviders.length > 0"
            class="login-secondary"
            size="large"
            @click="openThirdPartyLogin"
          >
            {{ t('layout.login.thirdPartyEntry') }}
          </el-button>
        </div>
      </template>

      <template v-else>
        <div class="third-party-title">{{ t('layout.login.thirdPartyTitle') }}</div>
        <div class="third-party-subtitle">{{ t('layout.login.thirdPartySubtitle') }}</div>
        <div class="third-party-buttons">
          <el-button
            v-for="provider in thirdPartyProviders"
            :key="provider.provider"
            class="third-party-button"
            size="large"
            @click="loginWithThirdParty(provider)"
          >
            <span class="third-party-button-content">
              <img
                v-if="provider.iconUrl"
                :src="provider.iconUrl"
                :alt="provider.displayName"
                class="third-party-icon"
                loading="lazy"
                referrerpolicy="no-referrer"
                @error="onProviderIconError(provider)"
              />
              <span v-else class="third-party-icon third-party-icon-fallback">
                {{ provider.displayName.slice(0, 1).toUpperCase() }}
              </span>
              <span class="third-party-label">
                {{ t('layout.login.thirdParty', { provider: provider.displayName }) }}
              </span>
            </span>
          </el-button>
        </div>
        <div class="login-link">
          <el-button link type="primary" @click="backToPasswordLogin">
            {{ t('layout.login.backToPassword') }}
          </el-button>
        </div>
      </template>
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
    background-color: var(--app-bg-page);
  }

  .login-card {
    width: 360px;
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

  .login-alert {
    margin-bottom: 16px;
  }

  .login-submit {
    width: 100%;
    margin-top: 8px;
  }

  .login-actions {
    display: flex;
    flex-direction: column;
    gap: 8px;
    margin-top: 12px;
  }

  .login-secondary {
    width: 100%;
    margin-left: 0;
  }

  .third-party-title {
    margin-bottom: 4px;
    color: var(--app-text-primary);
    font-size: 17px;
    font-weight: 600;
  }

  .third-party-subtitle {
    margin-bottom: 20px;
    color: var(--app-text-secondary);
    font-size: 13px;
  }

  .third-party-buttons {
    display: flex;
    flex-direction: column;
    gap: 10px;
  }

  .third-party-button {
    width: 100%;
    margin-left: 0;
    justify-content: flex-start;
  }

  .third-party-button-content {
    display: inline-flex;
    align-items: center;
    justify-content: flex-start;
    gap: 10px;
    width: 100%;
    text-align: left;
  }

  .third-party-label {
    min-width: 0;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  .third-party-icon {
    flex: 0 0 18px;
    width: 18px;
    height: 18px;
    margin-right: 0;
    border-radius: 4px;
    object-fit: contain;
  }

  .third-party-icon-fallback {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    background: var(--app-bg-hover);
    color: var(--app-text-secondary);
    font-size: 11px;
    font-weight: 600;
  }

  .login-link {
    display: flex;
    justify-content: center;
    margin-top: 16px;
  }
</style>
