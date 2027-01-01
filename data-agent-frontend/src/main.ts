/*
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
 */

import { createApp } from 'vue';
import { createPinia } from 'pinia';
import ElementPlus, { ElMessage, ElMessageBox } from 'element-plus';
import i18n, { translate } from './i18n';
import { translateErrorCode } from './i18n/errorMessages';
import { configureAuthHooks } from './api/request';
import 'element-plus/dist/index.css';
import 'element-plus/theme-chalk/dark/css-vars.css';
import router from './router';
import { permission } from './directives/permission';
import App from './App.vue';
import { useUserStore } from './stores/user';
import { useLocaleStore } from './stores/locale';
import { useSecondFactorStore } from './stores/secondFactor';
import './styles/theme.css';
import './styles/main.css';

const app = createApp(App);

const pinia = createPinia();
app.use(pinia);
app.directive('permission', permission);
// 启动时从 localStorage 恢复登录态（路由守卫据此决定是否放行）。
const userStore = useUserStore(pinia);
userStore.restore();
const secondFactorStore = useSecondFactorStore(pinia);
useLocaleStore(pinia);
let schemaUpgradeAlertShown = false;
configureAuthHooks({
  getToken: () => userStore.token || null,
  getStepUpToken: () => secondFactorStore.getStepUpToken(),
  requireStepUp: () => secondFactorStore.promptStepUp(),
  onSecondFactorSetupRequired: () => secondFactorStore.notifySetupRequired(),
  onUnauthorized: message => {
    secondFactorStore.clearStepUpToken();
    userStore.logout();
    localStorage.removeItem('userInfo');
    if (window.location.pathname !== '/login') window.location.href = '/login';
    else ElMessage.error(message);
  },
  onForbidden: () => window.dispatchEvent(new Event('permissions-changed')),
  showError: error => {
    if (error.errorCode === 'SECOND_FACTOR_SETUP_REQUIRED') {
      secondFactorStore.notifySetupRequired();
      return;
    }
    if (error.errorCode === 'PASSWORD_CHANGE_REQUIRED') {
      if (router.currentRoute.value.path !== '/change-password') {
        void router.push('/change-password');
      }
      return;
    }
    if (error.errorCode === 'SCHEMA_UPGRADE_REQUIRED') {
      if (schemaUpgradeAlertShown) return;
      schemaUpgradeAlertShown = true;
      const content =
        translate('errors.schemaUpgradeContent') ?? translateErrorCode(error.errorCode) ?? '';
      void ElMessageBox.alert(content, translate('errors.schemaUpgradeTitle'), {
        confirmButtonText: translate('errors.schemaUpgradeConfirm'),
        type: 'error',
      }).catch(() => {});
      return;
    }
    ElMessage.error(error.message);
  },
});

app.use(i18n);
app.use(router);
app.use(ElementPlus);

window.addEventListener('permissions-changed', async () => {
  const store = useUserStore(pinia);
  if (store.isLoggedIn) {
    try {
      await store.refreshPermissions();
      const current = router.currentRoute.value;
      await router.replace({
        path: current.path,
        query: current.query,
        hash: current.hash,
        force: true,
      });
    } catch {
      /* request handler displays errors */
    }
  }
});

app.mount('#app');
