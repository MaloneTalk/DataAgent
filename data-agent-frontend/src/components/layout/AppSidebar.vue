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
  import { ref, computed } from 'vue';
  import { useUserStore } from '@/stores/user';
  import { useRoute, useRouter } from 'vue-router';
  import { useI18n } from 'vue-i18n';

  interface MenuItem {
    path: string;
    titleKey: string;
    children?: MenuItem[];
  }

  const route = useRoute();
  const router = useRouter();
  const userStore = useUserStore();
  const { t } = useI18n();

  const isCollapse = ref(false);

  const menuItems: MenuItem[] = [
    { path: '/chat', titleKey: 'layout.menu.chat' },
    {
      path: '/resources',
      titleKey: 'layout.menu.resources',
      children: [
        { path: '/model-config', titleKey: 'layout.menu.modelConfig' },
        { path: '/data-source', titleKey: 'layout.menu.dataSource' },
        { path: '/data-source/drivers', titleKey: 'layout.menu.jdbcDriver' },
      ],
    },
    {
      path: '/semantic',
      titleKey: 'layout.menu.semantic',
      children: [
        { path: '/semantic/domain', titleKey: 'layout.menu.domain' },
        { path: '/semantic/table', titleKey: 'layout.menu.tableSemantic' },
        { path: '/semantic/metric', titleKey: 'layout.menu.metric' },
        { path: '/semantic/relation', titleKey: 'layout.menu.relation' },
      ],
    },
    {
      path: '/asset',
      titleKey: 'layout.menu.asset',
      children: [
        { path: '/asset/report', titleKey: 'layout.menu.report' },
        { path: '/asset/table-export', titleKey: 'layout.menu.tableExport' },
        { path: '/asset/evidence', titleKey: 'layout.menu.evidence' },
      ],
    },
    {
      path: '/system',
      titleKey: 'layout.menu.system',
      children: [
        { path: '/system/user', titleKey: 'layout.menu.user' },
        { path: '/system/role', titleKey: 'layout.menu.role' },
        { path: '/system/invite-code', titleKey: 'layout.menu.inviteCode' },
        { path: '/system/third-party-auth', titleKey: 'layout.menu.thirdPartyAuth' },
      ],
    },
  ];

  function canVisit(path: string) {
    const permission = router.resolve(path).meta.permission;
    return Boolean(permission && userStore.hasPermission(permission));
  }

  const visibleItems = computed(() =>
    menuItems
      .map(item => ({
        ...item,
        children: item.children?.filter(child => canVisit(child.path)),
      }))
      .filter(item => (item.children ? item.children.length > 0 : canVisit(item.path))),
  );

  const toggleSidebar = () => {
    isCollapse.value = !isCollapse.value;
  };
</script>

<template>
  <aside class="app-sidebar" :class="{ collapsed: isCollapse }">
    <el-menu :default-active="route.path" :collapse="isCollapse" router>
      <template v-for="item in visibleItems" :key="item.path">
        <el-sub-menu v-if="item.children" :index="item.path">
          <template #title>
            <span>{{ t(item.titleKey) }}</span>
          </template>
          <el-menu-item v-for="child in item.children" :key="child.path" :index="child.path">
            <span>{{ t(child.titleKey) }}</span>
          </el-menu-item>
        </el-sub-menu>
        <el-menu-item v-else :index="item.path">
          <span>{{ t(item.titleKey) }}</span>
        </el-menu-item>
      </template>
    </el-menu>
    <div class="sidebar-toggle" @click="toggleSidebar">
      <span>{{ isCollapse ? '»' : '«' }}</span>
    </div>
  </aside>
</template>

<style scoped>
  .app-sidebar {
    width: 200px;
    background-color: var(--app-bg-sidebar);
    border-right: 1px solid var(--app-border);
    display: flex;
    flex-direction: column;
    transition:
      width 0.2s,
      background-color 0.2s,
      border-color 0.2s;
    position: relative;
    flex-shrink: 0;
  }

  .app-sidebar.collapsed {
    width: 64px;
  }

  .app-sidebar :deep(.el-menu) {
    border-right: none;
    background-color: transparent;
  }

  .app-sidebar :deep(.el-menu-item),
  .app-sidebar :deep(.el-sub-menu__title) {
    width: calc(100% - 16px);
    box-sizing: border-box;
    color: var(--app-text-secondary);
    font-weight: 500;
    font-size: 13px;
    margin: 2px 8px;
    border-radius: 6px;
    height: 38px;
    line-height: 38px;
    cursor: pointer;
    transition: all 0.15s;
  }

  .app-sidebar :deep(.el-menu-item:hover),
  .app-sidebar :deep(.el-sub-menu__title:hover) {
    background-color: var(--app-bg-hover);
    color: var(--app-text-primary);
  }

  .app-sidebar :deep(.el-menu-item.is-active) {
    background-color: var(--app-accent);
    color: var(--app-accent-text);
  }

  .app-sidebar :deep(.el-menu-item.is-active:hover) {
    background-color: var(--app-accent);
    color: var(--app-accent-text);
  }

  .sidebar-toggle {
    position: absolute;
    bottom: 16px;
    left: 0;
    width: 100%;
    text-align: center;
    cursor: pointer;
    color: var(--app-text-muted);
    font-size: 16px;
    padding: 6px;
    transition: color 0.2s;
    user-select: none;
  }

  .sidebar-toggle:hover {
    color: var(--app-text-primary);
  }
</style>
