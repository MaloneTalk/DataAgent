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
  import { computed } from 'vue';
  import { useRoute, RouterView } from 'vue-router';
  import AppHeader from './components/layout/AppHeader.vue';
  import AppSidebar from './components/layout/AppSidebar.vue';

  const route = useRoute();
  const isLoginPage = computed(() => route.path === '/login');
</script>

<template>
  <div v-if="isLoginPage" class="login-container">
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
