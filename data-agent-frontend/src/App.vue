<!--
 * Copyright (C) 2026-2027 github.com/MaloneTalk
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
  import { computed, watch } from 'vue';
  import { useRoute, RouterView } from 'vue-router';
  import { useI18n } from 'vue-i18n';
  import AppHeader from './components/layout/AppHeader.vue';
  import AppSidebar from './components/layout/AppSidebar.vue';
  import { getElementLocale } from './i18n/locales';
  import { useLocaleStore } from './stores/locale';

  const route = useRoute();
  const localeStore = useLocaleStore();
  const { t, locale } = useI18n();
  const isGuestPage = computed(
    () =>
      route.path === '/login' ||
      route.path === '/register' ||
      route.path === '/oauth/callback' ||
      route.path === '/setup' ||
      route.path === '/change-password',
  );
  const elementLocale = computed(() => getElementLocale(localeStore.locale));

  watch(
    [() => route.meta.titleKey, locale],
    ([titleKey]) => {
      document.title = titleKey ? t(titleKey) : 'Data Agent';
    },
    { immediate: true },
  );
</script>

<template>
  <el-config-provider :locale="elementLocale">
    <div v-if="isGuestPage" class="login-container">
      <AppHeader :show-account="false" />
      <div class="login-main">
        <RouterView />
      </div>
    </div>
    <div v-else class="app-container">
      <AppHeader show-account />
      <div class="app-main">
        <AppSidebar />
        <main class="app-content">
          <RouterView />
        </main>
      </div>
    </div>
  </el-config-provider>
</template>

<style scoped>
  .login-container {
    display: flex;
    flex-direction: column;
    min-height: 100vh;
    background-color: var(--app-bg-page);
  }

  .login-main {
    display: flex;
    flex: 1;
    flex-direction: column;
    min-height: 0;
  }

  .app-container {
    display: flex;
    flex-direction: column;
    height: 100vh;
    background-color: var(--app-bg-page);
    transition: background-color 0.2s;
  }

  .app-main {
    display: flex;
    flex: 1;
    overflow: hidden;
  }

  .app-content {
    flex: 1;
    overflow-y: auto;
    padding: 20px;
    background-color: var(--app-bg-page);
    transition: background-color 0.2s;
  }
</style>
