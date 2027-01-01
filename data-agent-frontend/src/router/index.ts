/*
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
 */

import { createRouter, createWebHistory } from 'vue-router';
import type { RouteRecordRaw } from 'vue-router';
import { useUserStore } from '@/stores/user';
import { translate } from '@/i18n';

declare module 'vue-router' {
  interface RouteMeta {
    titleKey?: string;
    permission?: string | string[];
  }
}

const routes: RouteRecordRaw[] = [
  {
    path: '/forbidden',
    component: () => import('@/views/ForbiddenView.vue'),
    meta: { titleKey: 'layout.routes.forbidden' },
  },
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/views/login/LoginView.vue'),
    meta: { titleKey: 'layout.routes.login' },
  },
  {
    path: '/register',
    name: 'Register',
    component: () => import('@/views/register/RegisterView.vue'),
    meta: { titleKey: 'layout.routes.register' },
  },
  {
    path: '/oauth/callback',
    name: 'OAuthCallback',
    component: () => import('@/views/oauth/OAuthCallbackView.vue'),
    meta: { titleKey: 'layout.routes.oauthCallback' },
  },
  {
    path: '/setup',
    name: 'Setup',
    component: () => import('@/views/setup/SetupView.vue'),
    meta: { titleKey: 'layout.routes.setup' },
  },
  {
    path: '/change-password',
    name: 'ChangePassword',
    component: () => import('@/views/change-password/ChangePasswordView.vue'),
    meta: { titleKey: 'layout.routes.changePassword' },
  },
  {
    path: '/second-factor/verify',
    name: 'SecondFactorVerify',
    component: () => import('@/views/second-factor/VerifyView.vue'),
    meta: { titleKey: 'layout.routes.secondFactorVerify' },
  },
  {
    path: '/',
    redirect: '/chat',
  },
  {
    path: '/chat',
    name: 'Chat',
    component: () => import('@/views/chat/ChatView.vue'),
    meta: {
      titleKey: 'layout.routes.chat',
      permission: ['analysis:chat:use', 'analysis:session:read'],
    },
  },
  {
    path: '/chat/:sessionId',
    name: 'ChatSession',
    component: () => import('@/views/chat/ChatView.vue'),
    meta: {
      titleKey: 'layout.routes.chat',
      permission: ['analysis:chat:use', 'analysis:session:read'],
    },
  },
  {
    path: '/model-config',
    name: 'ModelConfig',
    component: () => import('@/views/model/ModelConfigView.vue'),
    meta: {
      titleKey: 'layout.routes.modelConfig',
      permission: ['analysis:chat:use', 'sys:model:read'],
    },
  },
  {
    path: '/data-source',
    name: 'DataSource',
    component: () => import('@/views/data-source/DataSource.vue'),
    meta: { titleKey: 'layout.routes.dataSource', permission: 'data:datasource:read' },
  },
  {
    path: '/data-source/drivers',
    name: 'JdbcDriverManage',
    component: () => import('@/views/data-source/JdbcDriverManage.vue'),
    meta: { titleKey: 'layout.routes.jdbcDriver', permission: 'data:jdbc-driver:read' },
  },
  {
    path: '/semantic',
    redirect: '/semantic/domain',
  },
  {
    path: '/semantic/domain',
    name: 'DomainManage',
    component: () => import('@/views/semantic/components/DomainManage.vue'),
    meta: { titleKey: 'layout.routes.domain', permission: 'semantic:domain:read' },
  },
  {
    path: '/semantic/table',
    name: 'TableSemanticManage',
    component: () => import('@/views/semantic/components/TableSemanticManage.vue'),
    meta: { titleKey: 'layout.routes.tableSemantic', permission: 'semantic:table:read' },
  },
  {
    path: '/semantic/metric',
    name: 'MetricManage',
    component: () => import('@/views/metric/MetricManage.vue'),
    meta: { titleKey: 'layout.routes.metric', permission: 'semantic:metric:read' },
  },
  {
    path: '/semantic/relation',
    name: 'RelationManage',
    component: () => import('@/views/semantic/components/RelationManage.vue'),
    meta: { titleKey: 'layout.routes.relation', permission: 'semantic:relation:read' },
  },
  {
    path: '/asset',
    redirect: '/asset/report',
  },
  {
    path: '/asset/report',
    name: 'ReportList',
    component: () => import('@/views/report/ReportList.vue'),
    meta: { titleKey: 'layout.routes.report', permission: 'asset:report:read' },
  },
  {
    path: '/asset/table-export',
    name: 'TableExportList',
    component: () => import('@/views/table-export/TableExportList.vue'),
    meta: { titleKey: 'layout.routes.tableExport', permission: 'asset:export:read' },
  },
  {
    path: '/asset/evidence',
    name: 'EvidenceList',
    component: () => import('@/views/evidence/EvidenceList.vue'),
    meta: { titleKey: 'layout.routes.evidence', permission: 'asset:evidence:read' },
  },
  {
    path: '/system',
    redirect: '/system/user',
  },
  {
    path: '/system/user',
    name: 'UserManage',
    component: () => import('@/views/sys-user/UserManage.vue'),
    meta: { titleKey: 'layout.routes.user', permission: 'sys:user:read' },
  },
  {
    path: '/system/role',
    name: 'RoleManage',
    component: () => import('@/views/sys-role/RoleManage.vue'),
    meta: { titleKey: 'layout.routes.role', permission: 'sys:role:read' },
  },
  {
    path: '/system/invite-code',
    name: 'InviteCodeManage',
    component: () => import('@/views/sys-invite/InviteCodeManage.vue'),
    meta: { titleKey: 'layout.routes.inviteCode', permission: 'sys:invite:read' },
  },
  {
    path: '/system/third-party-auth',
    name: 'ThirdPartyAuthManage',
    component: () => import('@/views/sys-third-party-auth/ThirdPartyAuthManage.vue'),
    meta: {
      titleKey: 'layout.routes.thirdPartyAuth',
      permission: 'sys:third-party-auth:read',
    },
  },
  {
    path: '/profile',
    name: 'Profile',
    component: () => import('@/views/profile/ProfileView.vue'),
    meta: { titleKey: 'layout.routes.profile' },
  },
  {
    path: '/settings/tokens',
    redirect: to => ({ path: '/profile', query: { ...to.query, tab: 'tokens' } }),
  },
  {
    path: '/settings/bindings',
    redirect: to => ({ path: '/profile', query: { ...to.query, tab: 'bindings' } }),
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
  document.title = to.meta.titleKey ? translate(to.meta.titleKey) : 'Data Agent';
  if (to.path === '/oauth/callback') return;
  const userStore = useUserStore();
  const isGuestOnly = to.path === '/login' || to.path === '/register' || to.path === '/setup';
  if (!userStore.isLoggedIn && !isGuestOnly) {
    return to.path === '/second-factor/verify'
      ? { path: '/login', query: { redirect: to.fullPath } }
      : '/login';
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
  if (userStore.userInfo?.mustChangePassword && to.path !== '/change-password') {
    return '/change-password';
  }
  const permission = to.meta.permission;
  if (isGuestOnly || (permission && !userStore.hasPermission(permission))) {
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
