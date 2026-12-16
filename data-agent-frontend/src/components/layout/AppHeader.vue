<!--
 * Copyright (C) 2026 github.com/MaloneTalk
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or any later version.
 *
 * This program is distributed in the hope that it will be useful
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 -->

<script setup lang="ts">
  import { computed, onMounted, ref } from 'vue';
  import {
    BulbFilled,
    BulbOutlined,
    GithubOutlined,
    InfoCircleOutlined,
    KeyOutlined,
    LogoutOutlined,
  } from '@ant-design/icons-vue';
  import { ElMessageBox } from 'element-plus';
  import { useRouter } from 'vue-router';
  import { fetchVersion } from '@/api/version';
  import { useThemeStore } from '@/stores/theme';
  import { useUserStore } from '@/stores/user';
  import { APP_REVISION, APP_VERSION } from '@/utils/appVersion';

  withDefaults(defineProps<{ showAccount?: boolean }>(), { showAccount: true });

  const themeStore = useThemeStore();
  const userStore = useUserStore();
  const router = useRouter();
  const frontendVersion = APP_VERSION;
  const frontendRevision = APP_REVISION;
  const backendVersion = ref('获取中');
  const backendRevision = ref<string | null>(null);

  function shortRevision(revision: string): string {
    return revision.length > 7 ? revision.slice(0, 7) : revision;
  }

  onMounted(async () => {
    try {
      const result = await fetchVersion();
      backendVersion.value = result.version;
      backendRevision.value = result.revision ?? null;
    } catch {
      backendVersion.value = '未知';
    }
  });
  const themeToggleLabel = computed(() =>
    themeStore.mode === 'light' ? '切换到深色模式' : '切换到浅色模式',
  );
  const themeToggleText = computed(() => (themeStore.mode === 'light' ? '深色模式' : '浅色模式'));

  async function onLogout() {
    try {
      await ElMessageBox.confirm('确定要退出登录吗？', '提示', {
        confirmButtonText: '登出',
        cancelButtonText: '取消',
        type: 'warning',
      });
    } catch {
      return;
    }
    userStore.logout();
    router.push('/login');
  }

  function onOpenTokens() {
    router.push('/settings/tokens');
  }
</script>

<template>
  <header class="app-header">
    <div class="header-left">
      <div class="logo">
        <span class="logo-text">Data Agent</span>
      </div>
    </div>
    <div class="header-right">
      <span v-if="showAccount && userStore.userInfo" class="user-name">
        {{ userStore.userInfo.displayName }}
      </span>
      <button
        class="theme-toggle"
        type="button"
        :title="themeToggleLabel"
        :aria-label="themeToggleLabel"
        @click="themeStore.toggle()"
      >
        <BulbOutlined v-if="themeStore.mode === 'light'" class="btn-icon" />
        <BulbFilled v-else class="btn-icon" />
        <span class="btn-label">{{ themeToggleText }}</span>
      </button>
      <button
        v-if="showAccount"
        v-permission="'access:pat:manage'"
        class="logout-btn"
        title="API 访问令牌"
        @click="onOpenTokens"
      >
        <KeyOutlined class="btn-icon" />
        <span class="btn-label">访问令牌</span>
      </button>
      <el-popover placement="bottom-end" trigger="click" :width="280">
        <template #reference>
          <button class="logout-btn" title="查看版本信息">
            <InfoCircleOutlined class="btn-icon" />
            <span class="btn-label">版本</span>
          </button>
        </template>
        <div class="version-popover">
          <div class="version-row">
            <span class="version-label">前端版本</span>
            <span class="version-value">{{ frontendVersion }}</span>
          </div>
          <div class="version-row">
            <span class="version-label">后端版本</span>
            <span class="version-value">{{ backendVersion }}</span>
          </div>
          <div v-if="frontendRevision" class="version-row">
            <span class="version-label">前端提交</span>
            <span class="version-value" :title="frontendRevision">
              {{ shortRevision(frontendRevision) }}
            </span>
          </div>
          <div v-if="backendRevision" class="version-row">
            <span class="version-label">后端提交</span>
            <span class="version-value" :title="backendRevision">
              {{ shortRevision(backendRevision) }}
            </span>
          </div>
        </div>
      </el-popover>
      <a
        class="logout-btn github-link"
        href="https://github.com/MaloneTalk/DataAgent"
        target="_blank"
        rel="noopener noreferrer"
        title="GitHub 仓库"
      >
        <GithubOutlined class="btn-icon" />
        <span class="btn-label">GitHub</span>
      </a>
      <button v-if="showAccount" class="logout-btn" title="登出" @click="onLogout">
        <LogoutOutlined class="btn-icon" />
        <span class="btn-label">登出</span>
      </button>
    </div>
  </header>
</template>

<style scoped>
  .app-header {
    display: flex;
    justify-content: space-between;
    align-items: center;
    height: 48px;
    padding: 0 20px;
    background-color: var(--app-bg-header);
    border-bottom: 1px solid var(--app-border);
    flex-shrink: 0;
    transition:
      background-color 0.2s,
      border-color 0.2s;
  }

  .header-left {
    display: flex;
    align-items: center;
  }

  .logo {
    display: flex;
    align-items: center;
    gap: 8px;
  }

  .logo-text {
    font-size: 16px;
    font-weight: 700;
    color: var(--app-text-primary);
    letter-spacing: -0.5px;
  }

  .header-right {
    display: flex;
    align-items: center;
    gap: 8px;
  }

  .theme-toggle {
    height: 32px;
    padding: 0 12px;
    border: 1px solid var(--app-border);
    border-radius: 6px;
    background: var(--app-bg-card);
    color: var(--app-text-primary);
    font-size: 13px;
    display: flex;
    align-items: center;
    justify-content: center;
    gap: 6px;
    cursor: pointer;
    transition:
      background-color 0.2s,
      border-color 0.2s;
  }

  .theme-toggle:hover {
    background: var(--app-bg-hover);
  }

  .user-name {
    font-size: 13px;
    color: var(--app-text-secondary);
    white-space: nowrap;
  }

  .version-popover {
    display: flex;
    flex-direction: column;
    gap: 8px;
    font-size: 12px;
  }

  .version-row {
    display: flex;
    justify-content: space-between;
    gap: 12px;
  }

  .version-label {
    flex-shrink: 0;
    color: var(--app-text-secondary);
  }

  .version-value {
    color: var(--app-text-primary);
    word-break: break-all;
  }

  .logout-btn {
    height: 32px;
    padding: 0 12px;
    border: 1px solid var(--app-border);
    border-radius: 6px;
    background: var(--app-bg-card);
    color: var(--app-text-primary);
    font-size: 13px;
    display: flex;
    align-items: center;
    justify-content: center;
    gap: 6px;
    cursor: pointer;
    transition:
      background-color 0.2s,
      border-color 0.2s;
  }

  .github-link {
    text-decoration: none;
  }

  .btn-icon {
    font-size: 14px;
  }

  @media (max-width: 900px) {
    .btn-label {
      display: none;
    }
  }

  .logout-btn:hover {
    background: var(--app-bg-hover);
  }
</style>
