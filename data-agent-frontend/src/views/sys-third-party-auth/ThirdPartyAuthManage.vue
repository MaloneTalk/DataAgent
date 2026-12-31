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
  import { ElMessage, ElMessageBox } from 'element-plus';
  import {
    deleteThirdPartyAuthProvider,
    disableThirdPartyAuthProvider,
    enableThirdPartyAuthProvider,
    listThirdPartyAuthProviders,
    type ThirdPartyAuthProvider,
  } from '@/api/thirdPartyAuth';
  import { formatDateTime } from '@/utils/dateTime';
  import { useUserStore } from '@/stores/user';
  import { useI18n } from 'vue-i18n';
  import ProviderFormDialog from './components/ProviderFormDialog.vue';

  const { t } = useI18n();
  const userStore = useUserStore();
  const hasManagePermission = computed(() =>
    userStore.hasPermission('sys:third-party-auth:manage'),
  );
  const providers = ref<ThirdPartyAuthProvider[]>([]);
  const loading = ref(false);
  const error = ref(false);
  const dialogVisible = ref(false);
  const editingProvider = ref<ThirdPartyAuthProvider | null>(null);

  onMounted(fetchList);

  async function fetchList() {
    loading.value = true;
    error.value = false;
    try {
      providers.value = await listThirdPartyAuthProviders();
    } catch {
      error.value = true;
    } finally {
      loading.value = false;
    }
  }

  function onCreate() {
    editingProvider.value = null;
    dialogVisible.value = true;
  }

  function onEdit(provider: ThirdPartyAuthProvider) {
    editingProvider.value = provider;
    dialogVisible.value = true;
  }

  async function onToggleStatus(provider: ThirdPartyAuthProvider) {
    const enabling = provider.status !== 'ACTIVE';
    const name = provider.displayName;
    try {
      await ElMessageBox.confirm(
        t(
          enabling ? 'system.thirdPartyAuth.enableConfirm' : 'system.thirdPartyAuth.disableConfirm',
          {
            name,
          },
        ),
        t('common.tip'),
        {
          confirmButtonText: t('common.confirm'),
          cancelButtonText: t('common.cancel'),
          type: 'warning',
        },
      );
    } catch {
      return;
    }
    try {
      if (enabling) {
        await enableThirdPartyAuthProvider(provider.id);
      } else {
        await disableThirdPartyAuthProvider(provider.id);
      }
      ElMessage.success(
        t(enabling ? 'system.thirdPartyAuth.enabled' : 'system.thirdPartyAuth.disabled', { name }),
      );
      await fetchList();
    } catch {
      // 请求层已提示
    }
  }

  async function onDelete(provider: ThirdPartyAuthProvider) {
    try {
      await ElMessageBox.confirm(
        t('system.thirdPartyAuth.deleteConfirm', { name: provider.displayName }),
        t('common.tip'),
        {
          confirmButtonText: t('common.delete'),
          cancelButtonText: t('common.cancel'),
          type: 'warning',
        },
      );
    } catch {
      return;
    }
    try {
      await deleteThirdPartyAuthProvider(provider.id);
      ElMessage.success(t('system.thirdPartyAuth.deleted'));
      await fetchList();
    } catch {
      // 请求层已提示
    }
  }

  async function copyCallback(provider: ThirdPartyAuthProvider) {
    if (!provider.callbackUrl) return;
    try {
      await navigator.clipboard.writeText(provider.callbackUrl);
      ElMessage.success(t('system.thirdPartyAuth.callbackCopied'));
    } catch {
      ElMessage.error(t('system.thirdPartyAuth.copyFailed'));
    }
  }
</script>

<template>
  <div>
    <div class="page-header">
      <h2 class="page-title">{{ t('system.thirdPartyAuth.title') }}</h2>
      <el-button v-permission="'sys:third-party-auth:manage'" type="primary" @click="onCreate">
        {{ t('system.thirdPartyAuth.create') }}
      </el-button>
    </div>

    <el-alert
      type="info"
      :closable="false"
      show-icon
      :title="t('system.thirdPartyAuth.tipTitle')"
      :description="t('system.thirdPartyAuth.tipDescription')"
      class="provider-tip"
    />

    <el-table v-loading="loading" :data="providers" style="width: 100%">
      <el-table-column :label="t('system.thirdPartyAuth.displayName')" min-width="160">
        <template #default="{ row }">
          <div class="provider-cell">
            <img
              v-if="row.iconUrl"
              :src="row.iconUrl"
              :alt="row.displayName"
              class="provider-icon"
              loading="lazy"
              referrerpolicy="no-referrer"
              @error="row.iconUrl = null"
            />
            <span v-else class="provider-icon provider-icon-fallback">
              {{ row.displayName.slice(0, 1).toUpperCase() }}
            </span>
            <span>{{ row.displayName }}</span>
          </div>
        </template>
      </el-table-column>
      <el-table-column :label="t('system.thirdPartyAuth.code')" min-width="120">
        <template #default="{ row }">
          <code>{{ row.code }}</code>
        </template>
      </el-table-column>
      <el-table-column :label="t('system.thirdPartyAuth.status')" width="100">
        <template #default="{ row }">
          <el-tag :type="row.status === 'ACTIVE' ? 'success' : 'info'">
            {{ row.status === 'ACTIVE' ? t('common.enabled') : t('common.disabled') }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column :label="t('system.thirdPartyAuth.callbackUrl')" min-width="260">
        <template #default="{ row }">
          <div class="callback-cell">
            <span class="callback-text">{{ row.callbackUrl || '-' }}</span>
            <el-button v-if="row.callbackUrl" link type="primary" @click="copyCallback(row)">
              {{ t('common.copy') }}
            </el-button>
          </div>
        </template>
      </el-table-column>
      <el-table-column :label="t('system.thirdPartyAuth.clientId')" min-width="180">
        <template #default="{ row }">
          <span class="callback-text">{{ row.clientId }}</span>
        </template>
      </el-table-column>
      <el-table-column :label="t('common.updatedAt')" min-width="170">
        <template #default="{ row }">{{ formatDateTime(row.updateTime) }}</template>
      </el-table-column>
      <el-table-column :label="t('common.actions')" width="240">
        <template #default="{ row }">
          <template v-if="hasManagePermission">
            <el-button link type="primary" @click="onEdit(row)">
              {{ t('common.edit') }}
            </el-button>
            <el-button link type="primary" @click="onToggleStatus(row)">
              {{ row.status === 'ACTIVE' ? t('common.disabled') : t('common.enabled') }}
            </el-button>
            <el-button link type="danger" @click="onDelete(row)">
              {{ t('common.delete') }}
            </el-button>
          </template>
        </template>
      </el-table-column>
    </el-table>

    <div v-if="error" class="error-tip">
      {{ t('errors.loadFailed') }}
      <el-button type="primary" link @click="fetchList">{{ t('common.retry') }}</el-button>
    </div>

    <ProviderFormDialog v-model="dialogVisible" :provider="editingProvider" @saved="fetchList" />
  </div>
</template>

<style scoped>
  .provider-tip {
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

  .callback-cell {
    display: flex;
    align-items: center;
    gap: 8px;
  }

  .callback-text {
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  .error-tip {
    padding: 16px 0;
    color: var(--app-accent);
    font-size: 14px;
    text-align: center;
  }
</style>
