/*
 * Copyright (C) 2026 github.com/MaloneTalk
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
 */

import { createRouter, createWebHistory } from 'vue-router';
import type { RouteRecordRaw } from 'vue-router';
import { useUserStore } from '@/stores/user';

declare module 'vue-router' {
  interface RouteMeta {
    permission?: string | string[];
  }
}

const routes: RouteRecordRaw[] = [
  {
    path: '/forbidden',
    component: () => import('@/views/ForbiddenView.vue'),
    meta: { title: '暂无访问权限' },
  },
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/views/login/LoginView.vue'),
    meta: { title: '登录' },
  },
  {
    path: '/',
    redirect: '/chat',
  },
  {
    path: '/chat',
    name: 'Chat',
    component: () => import('@/views/chat/ChatView.vue'),
    meta: { title: 'AI 智能分析', permission: ['analysis:chat:use', 'analysis:session:read'] },
  },
  {
    path: '/chat/:sessionId',
    name: 'ChatSession',
    component: () => import('@/views/chat/ChatView.vue'),
    meta: { title: 'AI 智能分析', permission: ['analysis:chat:use', 'analysis:session:read'] },
  },
  {
    path: '/model-config',
    name: 'ModelConfig',
    component: () => import('@/views/model/ModelConfigView.vue'),
    meta: {
      title: '模型配置',
      permission: ['analysis:chat:use', 'sys:model:read'],
    },
  },
  {
    path: '/data-source',
    name: 'DataSource',
    component: () => import('@/views/data-source/DataSource.vue'),
    meta: { title: '数据源管理', permission: 'data:datasource:read' },
  },
  {
    path: '/semantic',
    redirect: '/semantic/domain',
  },
  {
    path: '/semantic/domain',
    name: 'DomainManage',
    component: () => import('@/views/semantic/components/DomainManage.vue'),
    meta: { title: '数据领域', permission: 'semantic:domain:read' },
  },
  {
    path: '/semantic/table',
    name: 'TableSemanticManage',
    component: () => import('@/views/semantic/components/TableSemanticManage.vue'),
    meta: { title: '表语义', permission: 'semantic:table:read' },
  },
  {
    path: '/semantic/metric',
    name: 'MetricManage',
    component: () => import('@/views/metric/MetricManage.vue'),
    meta: { title: '指标口径', permission: 'semantic:metric:read' },
  },
  {
    path: '/semantic/relation',
    name: 'RelationManage',
    component: () => import('@/views/semantic/components/RelationManage.vue'),
    meta: { title: '逻辑外键', permission: 'semantic:relation:read' },
  },
  {
    path: '/asset',
    redirect: '/asset/report',
  },
  {
    path: '/asset/report',
    name: 'ReportList',
    component: () => import('@/views/report/ReportList.vue'),
    meta: { title: '报告管理', permission: 'asset:report:read' },
  },
  {
    path: '/asset/table-export',
    name: 'TableExportList',
    component: () => import('@/views/table-export/TableExportList.vue'),
    meta: { title: '表格导出', permission: 'asset:export:read' },
  },
  {
    path: '/asset/evidence',
    name: 'EvidenceList',
    component: () => import('@/views/evidence/EvidenceList.vue'),
    meta: { title: '数据证据', permission: 'asset:evidence:read' },
  },
  {
    path: '/system',
    redirect: '/system/user',
  },
  {
    path: '/system/user',
    name: 'UserManage',
    component: () => import('@/views/sys-user/UserManage.vue'),
    meta: { title: '用户管理', permission: 'sys:user:read' },
  },
  {
    path: '/system/role',
    name: 'RoleManage',
    component: () => import('@/views/sys-role/RoleManage.vue'),
    meta: { title: '角色管理', permission: 'sys:role:read' },
  },
  {
    path: '/settings/tokens',
    name: 'PatManage',
    component: () => import('@/views/settings/PatView.vue'),
    meta: { title: 'API 访问令牌', permission: 'access:pat:manage' },
  },
  {
    path: '/metric',
    redirect: '/semantic/metric',
  },
  {
    path: '/sys-user',
    redirect: '/system/user',
  },
  {
    path: '/sys-role',
    redirect: '/system/role',
  },
  {
    path: '/report',
    redirect: '/asset/report',
  },
  {
    path: '/table-export',
    redirect: '/asset/table-export',
  },
];

const router = createRouter({
  history: createWebHistory(),
  routes,
});

router.beforeEach(async to => {
  document.title = `${to.meta.title || 'Data Agent'}`;
  const userStore = useUserStore();
  if (!userStore.isLoggedIn && to.path !== '/login') {
    return '/login';
  }
  if (!userStore.isLoggedIn) return;
  if (!userStore.userInfo) {
    try {
      await userStore.refreshPermissions();
    } catch {
      userStore.logout();
      return '/login';
    }
  }
  const permission = to.meta.permission;
  if (to.path === '/login' || (permission && !userStore.hasPermission(permission))) {
    return (
      routes.find(
        route =>
          !route.path.includes(':') &&
          route.meta?.permission &&
          userStore.hasPermission(route.meta.permission),
      )?.path || '/forbidden'
    );
  }
});

export default router;
