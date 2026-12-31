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
  import { onMounted, ref } from 'vue';
  import { useRoute, useRouter } from 'vue-router';
  import { ElMessage } from 'element-plus';
  import { exchangeThirdPartyCode } from '@/api/auth';
  import { ApiError } from '@/api/request';
  import { translateErrorCode } from '@/i18n/errorMessages';
  import { useUserStore } from '@/stores/user';
  import { useI18n } from 'vue-i18n';

  const route = useRoute();
  const router = useRouter();
  const userStore = useUserStore();
  const { t } = useI18n();

  const loading = ref(true);
  const errorMessage = ref('');

  onMounted(async () => {
    const result = typeof route.query.result === 'string' ? route.query.result : '';
    const provider = typeof route.query.provider === 'string' ? route.query.provider : '';
    if (result === 'bound') {
      await router.replace({
        path: '/profile',
        query: { tab: 'bindings', ...(provider ? { bound: provider } : {}) },
      });
      return;
    }
    const errorCode = typeof route.query.error === 'string' ? route.query.error : '';
    if (errorCode || result === 'error') {
      errorMessage.value = translateErrorCode(errorCode) ?? t('layout.oauthCallback.errorDefault');
      loading.value = false;
      return;
    }
    const code = typeof route.query.code === 'string' ? route.query.code : '';
    if (!code) {
      errorMessage.value = t('layout.oauthCallback.missingCode');
      loading.value = false;
      return;
    }
    try {
      const result = await exchangeThirdPartyCode(code);
      userStore.applyLoginResult(result);
      ElMessage.success(t('layout.login.success'));
      if (result.user.mustChangePassword) {
        await router.replace('/change-password');
      } else {
        await router.replace('/chat');
      }
    } catch (error) {
      if (error instanceof ApiError) {
        errorMessage.value = error.message;
      } else {
        errorMessage.value = t('layout.oauthCallback.errorDefault');
      }
    } finally {
      loading.value = false;
    }
  });
</script>

<template>
  <div class="oauth-callback-page">
    <div class="oauth-callback-card">
      <div class="callback-title">Data Agent</div>
      <div v-if="loading" class="callback-status">
        <span>{{ t('layout.oauthCallback.processing') }}</span>
      </div>
      <template v-else>
        <el-alert
          v-if="errorMessage"
          :title="errorMessage"
          type="error"
          :closable="false"
          show-icon
          class="callback-alert"
        />
        <el-button type="primary" class="callback-button" @click="router.replace('/login')">
          {{ t('layout.oauthCallback.backToLogin') }}
        </el-button>
      </template>
    </div>
  </div>
</template>

<style scoped>
  .oauth-callback-page {
    display: flex;
    flex: 1;
    align-items: center;
    justify-content: center;
    min-height: 0;
    background-color: var(--app-bg-page);
  }

  .oauth-callback-card {
    width: 360px;
    padding: 32px;
    background-color: var(--app-bg-card);
    border: 1px solid var(--app-border);
    border-radius: 12px;
    box-shadow: var(--app-shadow-lg);
  }

  .callback-title {
    margin-bottom: 20px;
    color: var(--app-text-primary);
    font-size: 22px;
    font-weight: 700;
    letter-spacing: -0.5px;
  }

  .callback-status {
    display: flex;
    align-items: center;
    gap: 8px;
    color: var(--app-text-secondary);
    font-size: 14px;
  }

  .callback-alert {
    margin-bottom: 16px;
  }

  .callback-button {
    width: 100%;
  }
</style>
