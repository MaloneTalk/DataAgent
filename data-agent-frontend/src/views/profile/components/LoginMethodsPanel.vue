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
  import { computed, onMounted, ref } from 'vue';
  import { useRoute, useRouter } from 'vue-router';
  import { ElMessage, ElMessageBox } from 'element-plus';
  import {
    bindThirdPartyAccount,
    fetchThirdPartyProviders,
    fetchUserIdentities,
    unbindThirdPartyAccount,
    updateLocalLoginEnabled,
    type ThirdPartyProvider,
    type UserIdentity,
  } from '@/api/auth';
  import { useUserStore } from '@/stores/user';
  import { formatDateTime } from '@/utils/dateTime';
  import { useI18n } from 'vue-i18n';

  const { t } = useI18n();
  const route = useRoute();
  const router = useRouter();
  const userStore = useUserStore();

  const providers = ref<ThirdPartyProvider[]>([]);
  const identities = ref<UserIdentity[]>([]);
  const loading = ref(false);
  const error = ref(false);
  const localLoginBusy = ref(false);

  const localLoginEnabled = computed(() => userStore.userInfo?.localLoginEnabled !== false);
  const enabledProviderCodes = computed(() => new Set(providers.value.map(item => item.provider)));
  const hasEnabledBinding = computed(() =>
    identities.value.some(identity => enabledProviderCodes.value.has(identity.provider)),
  );
  const disableSwitchBlocked = computed(() => localLoginEnabled.value && !hasEnabledBinding.value);

  const identityByProvider = computed(() => {
    const map = new Map<string, UserIdentity>();
    identities.value.forEach(identity => map.set(identity.provider, identity));
    return map;
  });

  const providerRows = computed(() => {
    const rows = providers.value.map(provider => ({
      provider: provider.provider,
      displayName: provider.displayName,
      iconUrl: provider.iconUrl ?? '',
      bindable: true,
    }));
    identities.value.forEach(identity => {
      if (!rows.some(row => row.provider === identity.provider)) {
        rows.push({
          provider: identity.provider,
          displayName: identity.providerDisplayName || identity.provider,
          iconUrl: '',
          bindable: false,
        });
      }
    });
    return rows;
  });

  onMounted(async () => {
    await fetchData();
    const boundProvider = typeof route.query.bound === 'string' ? route.query.bound : '';
    if (boundProvider) {
      const name = providerName(boundProvider);
      ElMessage.success(t('system.identity.bindSuccess', { provider: name }));
      await router.replace({ path: '/profile', query: { tab: 'bindings' } });
    }
  });

  async function fetchData() {
    loading.value = true;
    error.value = false;
    try {
      const [providerList, identityList] = await Promise.all([
        fetchThirdPartyProviders(),
        fetchUserIdentities(),
      ]);
      providers.value = providerList;
      identities.value = identityList;
    } catch {
      error.value = true;
    } finally {
      loading.value = false;
    }
  }

  function providerName(code: string) {
    return (
      providers.value.find(item => item.provider === code)?.displayName ??
      identities.value.find(item => item.provider === code)?.providerDisplayName ??
      code
    );
  }

  async function onBind(provider: { provider: string }) {
    try {
      const result = await bindThirdPartyAccount(provider.provider);
      window.location.href = result.authorizeUrl;
    } catch {
      // 错误由请求拦截器提示
    }
  }

  async function onLocalLoginChange(value: string | number | boolean) {
    if (localLoginBusy.value) return;
    const nextEnabled = Boolean(value);
    if (!nextEnabled) {
      if (!hasEnabledBinding.value) {
        ElMessage.warning(t('layout.profile.login.needBindingHint'));
        return;
      }
      try {
        await ElMessageBox.confirm(t('layout.profile.login.disableConfirm'), t('common.tip'), {
          confirmButtonText: t('common.confirm'),
          cancelButtonText: t('common.cancel'),
          type: 'warning',
        });
      } catch {
        return;
      }
    }
    localLoginBusy.value = true;
    try {
      const updated = await updateLocalLoginEnabled({ enabled: nextEnabled });
      userStore.setUserInfo(updated);
      ElMessage.success(
        t(
          nextEnabled
            ? 'layout.profile.login.enableSuccess'
            : 'layout.profile.login.disableSuccess',
        ),
      );
      if (updated.mustChangePassword) {
        await router.replace('/change-password');
      }
    } catch {
      // 请求层统一提示
    } finally {
      localLoginBusy.value = false;
    }
  }

  async function onUnbind(identity: UserIdentity) {
    const name = providerName(identity.provider);
    try {
      await ElMessageBox.confirm(
        t(
          localLoginEnabled.value
            ? 'system.identity.unbindConfirm'
            : 'layout.profile.login.unbindConfirmLocalDisabled',
          { provider: name },
        ),
        t('common.tip'),
        {
          confirmButtonText: t('system.identity.unbind'),
          cancelButtonText: t('common.cancel'),
          type: 'warning',
        },
      );
    } catch {
      return;
    }
    try {
      await unbindThirdPartyAccount(identity.provider);
      ElMessage.success(t('system.identity.unbindSuccess', { provider: name }));
      await fetchData();
    } catch {
      // 错误由请求拦截器提示
    }
  }
</script>

<template>
  <div>
    <div class="local-login-card">
      <div class="local-login-info">
        <div class="local-login-title">{{ t('layout.profile.login.localLoginTitle') }}</div>
        <div class="local-login-description">
          {{ t('layout.profile.login.localLoginDescription') }}
        </div>
        <div v-if="disableSwitchBlocked" class="local-login-hint">
          {{ t('layout.profile.login.needBindingHint') }}
        </div>
      </div>
      <el-switch
        :model-value="localLoginEnabled"
        :loading="localLoginBusy"
        :disabled="localLoginBusy || disableSwitchBlocked"
        @change="onLocalLoginChange"
      />
    </div>

    <el-alert
      type="info"
      :closable="false"
      show-icon
      :title="t('system.identity.tipTitle')"
      :description="t('system.identity.tipDescription')"
      class="identity-tip"
    />

    <el-table v-loading="loading" :data="providerRows" style="width: 100%">
      <el-table-column :label="t('system.identity.provider')" min-width="180">
        <template #default="{ row }">
          <div class="provider-cell">
            <img
              v-if="row.iconUrl"
              :src="row.iconUrl"
              :alt="row.displayName"
              class="provider-icon"
              loading="lazy"
              referrerpolicy="no-referrer"
              @error="row.iconUrl = ''"
            />
            <span v-else class="provider-icon provider-icon-fallback">
              {{ row.displayName.slice(0, 1).toUpperCase() }}
            </span>
            <span>{{ row.displayName }}</span>
          </div>
        </template>
      </el-table-column>
      <el-table-column :label="t('system.identity.boundAccount')" min-width="200">
        <template #default="{ row }">
          <template v-if="identityByProvider.get(row.provider)">
            <span>
              {{
                identityByProvider.get(row.provider)?.externalDisplayName ||
                t('system.identity.unnamedAccount')
              }}
            </span>
          </template>
          <span v-else class="unbound-text">{{ t('system.identity.unbound') }}</span>
        </template>
      </el-table-column>
      <el-table-column :label="t('common.createdAt')" min-width="170">
        <template #default="{ row }">
          <template v-if="identityByProvider.get(row.provider)">
            {{ formatDateTime(identityByProvider.get(row.provider)!.createTime) }}
          </template>
          <span v-else>-</span>
        </template>
      </el-table-column>
      <el-table-column :label="t('common.actions')" width="140">
        <template #default="{ row }">
          <el-button
            v-if="identityByProvider.get(row.provider)"
            link
            type="danger"
            @click="onUnbind(identityByProvider.get(row.provider)!)"
          >
            {{ t('system.identity.unbind') }}
          </el-button>
          <el-button v-else-if="row.bindable" link type="primary" @click="onBind(row)">
            {{ t('system.identity.bind') }}
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <div v-if="error" class="error-tip">
      {{ t('errors.loadFailed') }}
      <el-button type="primary" link @click="fetchData">{{ t('common.retry') }}</el-button>
    </div>
  </div>
</template>

<style scoped>
  .local-login-card {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 24px;
    margin-bottom: 16px;
    padding: 16px 20px;
    border: 1px solid var(--app-border);
    border-radius: 8px;
    background: var(--app-bg-card);
  }

  .local-login-info {
    display: flex;
    flex-direction: column;
    gap: 4px;
  }

  .local-login-title {
    font-size: 14px;
    font-weight: 600;
    color: var(--app-text-primary);
  }

  .local-login-description,
  .local-login-hint {
    font-size: 13px;
    color: var(--app-text-secondary);
  }

  .local-login-hint {
    color: var(--app-accent);
  }

  .identity-tip {
    margin-bottom: 16px;
  }

  .provider-cell {
    display: flex;
    align-items: center;
    gap: 8px;
  }

  .provider-icon {
    width: 18px;
    height: 18px;
    border-radius: 4px;
    object-fit: contain;
  }

  .provider-icon-fallback {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    background: var(--app-bg-hover);
    color: var(--app-text-secondary);
    font-size: 11px;
    font-weight: 600;
  }

  .unbound-text {
    color: var(--app-text-muted);
  }

  .error-tip {
    padding: 16px 0;
    color: var(--app-accent);
    font-size: 14px;
    text-align: center;
  }
</style>
