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
  import { computed, onMounted, ref, watch } from 'vue';
  import { useRoute, useRouter } from 'vue-router';
  import { useI18n } from 'vue-i18n';
  import BasicInfoPanel from './components/BasicInfoPanel.vue';
  import LoginMethodsPanel from './components/LoginMethodsPanel.vue';
  import PatPanel from './components/PatPanel.vue';
  import SecondFactorPanel from './components/SecondFactorPanel.vue';
  import ChangePasswordForm from '@/components/common/ChangePasswordForm.vue';
  import { useUserStore } from '@/stores/user';

  type ProfileTab = 'profile' | 'security' | 'secondFactor' | 'bindings' | 'tokens';

  const { t } = useI18n();
  const route = useRoute();
  const router = useRouter();
  const userStore = useUserStore();

  const availableTabs = computed<ProfileTab[]>(() => {
    const tabs: ProfileTab[] = ['profile', 'security', 'secondFactor', 'bindings'];
    if (userStore.hasPermission('access:pat:manage')) {
      tabs.push('tokens');
    }
    return tabs;
  });

  function resolveTab(value: unknown): ProfileTab {
    const candidate = typeof value === 'string' ? value : '';
    return availableTabs.value.includes(candidate as ProfileTab)
      ? (candidate as ProfileTab)
      : 'profile';
  }

  const activeTab = ref<ProfileTab>(resolveTab(route.query.tab));

  watch(
    () => route.query.tab,
    tab => {
      activeTab.value = resolveTab(tab);
    },
  );

  watch(availableTabs, tabs => {
    if (!tabs.includes(activeTab.value)) {
      activeTab.value = 'profile';
    }
  });

  function onTabChange(tab: string | number) {
    const next = resolveTab(tab);
    activeTab.value = next;
    const query = { ...route.query };
    if (next === 'profile') {
      delete query.tab;
    } else {
      query.tab = next;
    }
    void router.replace({ path: '/profile', query });
  }

  onMounted(async () => {
    try {
      await userStore.refreshPermissions();
    } catch {
      // 认证失败由请求层处理
    }
    activeTab.value = resolveTab(route.query.tab);
  });
</script>

<template>
  <div class="profile-page">
    <div class="page-header">
      <h2 class="page-title">{{ t('layout.profile.title') }}</h2>
    </div>

    <el-tabs :model-value="activeTab" @tab-change="onTabChange">
      <el-tab-pane :label="t('layout.profile.tabs.profile')" name="profile">
        <BasicInfoPanel v-if="activeTab === 'profile'" />
      </el-tab-pane>
      <el-tab-pane :label="t('layout.profile.tabs.security')" name="security">
        <div v-if="activeTab === 'security'" class="security-panel">
          <el-alert
            v-if="userStore.userInfo && !userStore.userInfo.localLoginEnabled"
            type="info"
            :closable="false"
            show-icon
            :title="t('layout.profile.security.localLoginDisabledTitle')"
            :description="t('layout.profile.security.localLoginDisabledDescription')"
          />
          <div v-else class="password-form-wrap">
            <div class="password-form-subtitle">
              {{ t('layout.changePassword.subtitle') }}
            </div>
            <ChangePasswordForm />
          </div>
        </div>
      </el-tab-pane>
      <el-tab-pane :label="t('layout.profile.tabs.secondFactor')" name="secondFactor">
        <SecondFactorPanel v-if="activeTab === 'secondFactor'" />
      </el-tab-pane>
      <el-tab-pane :label="t('layout.profile.tabs.bindings')" name="bindings">
        <LoginMethodsPanel v-if="activeTab === 'bindings'" />
      </el-tab-pane>
      <el-tab-pane
        v-if="userStore.hasPermission('access:pat:manage')"
        :label="t('layout.profile.tabs.tokens')"
        name="tokens"
      >
        <PatPanel v-if="activeTab === 'tokens'" />
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<style scoped>
  .security-panel {
    max-width: 520px;
  }

  .password-form-subtitle {
    margin-bottom: 16px;
    font-size: 13px;
    color: var(--app-text-secondary);
  }

  .password-form-wrap {
    padding: 20px;
    border: 1px solid var(--app-border);
    border-radius: 8px;
    background: var(--app-bg-card);
  }
</style>
