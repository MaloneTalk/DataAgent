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
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

import { computed, onBeforeUnmount, ref, type Ref } from 'vue';
import { useI18n } from 'vue-i18n';
import { ElMessage } from 'element-plus';
import {
  confirmJdbcDriverClass,
  getJdbcDriver,
  installJdbcDriver,
  type JdbcDriver,
} from '@/api/jdbcDriver';
import { translateErrorCode } from '@/i18n/errorMessages';

interface JdbcDriverDialogOptions {
  driver?: JdbcDriver;
  dialogVisible: Ref<boolean>;
  onSaved: () => void;
}

export function useJdbcDriverDialog(options: JdbcDriverDialogOptions) {
  const { driver, dialogVisible, onSaved } = options;
  const { t } = useI18n();
  const loading = ref(false);
  const currentDriver = ref<JdbcDriver | undefined>(
    driver && (driver.status === 'PENDING_CONFIRM' || driver.status === 'INSTALLING')
      ? driver
      : undefined,
  );
  const selectedDriverClass = ref(driver?.candidateDriverClasses[0] ?? '');
  const choosingExisting = ref(false);
  const installError = ref('');
  const installWarning = ref('');
  const installing = computed(() => currentDriver.value?.status === 'INSTALLING');
  let pollTimer: ReturnType<typeof setTimeout> | undefined;

  const clearPoll = () => {
    if (pollTimer) {
      clearTimeout(pollTimer);
      pollTimer = undefined;
    }
  };

  const pollDriver = async (id: number) => {
    try {
      const current = await getJdbcDriver(id);
      if (!dialogVisible.value) {
        clearPoll();
        return;
      }
      handleDriverStatus(current);
    } catch {
      loading.value = false;
      clearPoll();
    }
  };

  const schedulePoll = (id: number) => {
    clearPoll();
    pollTimer = setTimeout(() => pollDriver(id), 1000);
  };

  const handleDriverStatus = (current: JdbcDriver) => {
    choosingExisting.value = false;
    currentDriver.value = current;
    if (current.status === 'INSTALLING') {
      loading.value = false;
      schedulePoll(current.id);
      return;
    }
    if (current.status === 'PENDING_CONFIRM') {
      loading.value = false;
      clearPoll();
      selectedDriverClass.value = current.candidateDriverClasses[0] ?? '';
      return;
    }
    if (current.status === 'READY') {
      clearPoll();
      loading.value = false;
      currentDriver.value = undefined;
      ElMessage.success(t('datasource.driver.installSuccess'));
      onSaved();
      dialogVisible.value = false;
      return;
    }
    clearPoll();
    loading.value = false;
    currentDriver.value = undefined;
    const message =
      translateErrorCode(current.errorCode) ??
      current.errorMessage ??
      t('datasource.driver.installFailed');
    installError.value = message;
    ElMessage.error(message);
  };

  const handleInstallResult = (result: JdbcDriver) => {
    if (result.status === 'READY' && result.candidateDriverClasses.length > 1) {
      loading.value = false;
      currentDriver.value = result;
      choosingExisting.value = true;
      selectedDriverClass.value = '';
      onSaved();
      return;
    }
    if (result.status === 'READY') {
      loading.value = false;
      installWarning.value = t('datasource.driver.alreadyInstalled');
      return;
    }
    if (result.status === 'INSTALLING') {
      onSaved();
    }
    handleDriverStatus(result);
  };

  const handleConfirm = async () => {
    if (loading.value || !currentDriver.value || !selectedDriverClass.value) return;
    loading.value = true;
    try {
      const result = await confirmJdbcDriverClass(
        currentDriver.value.id,
        selectedDriverClass.value,
      );
      handleDriverStatus(result);
    } catch {
      loading.value = false;
      // 错误由统一拦截器提示。
    }
  };

  const handleChooseExisting = async () => {
    if (loading.value || !currentDriver.value || !selectedDriverClass.value) return;
    loading.value = true;
    try {
      const result = await installJdbcDriver({
        coordinates: `${currentDriver.value.groupId}:${currentDriver.value.artifactId}:${currentDriver.value.version}`,
        driverClassName: selectedDriverClass.value,
      });
      if (result.status === 'READY') {
        loading.value = false;
        choosingExisting.value = false;
        currentDriver.value = undefined;
        installWarning.value = t('datasource.driver.alreadyInstalled');
        return;
      }
      if (result.status === 'INSTALLING') {
        onSaved();
      }
      handleDriverStatus(result);
    } catch {
      loading.value = false;
      // 错误由统一拦截器提示。
    }
  };

  onBeforeUnmount(clearPoll);
  if (driver?.status === 'INSTALLING') {
    schedulePoll(driver.id);
  }

  return {
    loading,
    currentDriver,
    selectedDriverClass,
    choosingExisting,
    installError,
    installWarning,
    installing,
    handleDriverStatus,
    handleInstallResult,
    handleConfirm,
    handleChooseExisting,
  };
}
