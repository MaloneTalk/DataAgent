<!--
 * Copyright (C) 2026-2027 github.com/MaloneTalk
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 -->

<script setup lang="ts">
  import { ref, onMounted, onBeforeUnmount } from 'vue';
  import { useRouter } from 'vue-router';
  import { useI18n } from 'vue-i18n';
  import { ElMessage, ElMessageBox } from 'element-plus';
  import {
    deleteJdbcDriver,
    getJdbcDriverRuntimeExtension,
    getJdbcDrivers,
    type JdbcDriver,
  } from '@/api/jdbcDriver';
  import { translateErrorCode } from '@/i18n/errorMessages';
  import JdbcDriverMavenDialog from './components/JdbcDriverMavenDialog.vue';
  import JdbcDriverUploadDialog from './components/JdbcDriverUploadDialog.vue';

  const router = useRouter();
  const { t } = useI18n();
  const list = ref<JdbcDriver[]>([]);
  const loading = ref(false);
  const error = ref(false);
  const mavenVisible = ref(false);
  const uploadVisible = ref(false);
  const runtimeExtensionEnabled = ref(false);
  const runtimeExtensionLoaded = ref(false);
  const selectedPending = ref<JdbcDriver>();
  let pollTimer: ReturnType<typeof setTimeout> | undefined;

  const clearPoll = () => {
    if (pollTimer) {
      clearTimeout(pollTimer);
      pollTimer = undefined;
    }
  };

  const schedulePoll = () => {
    clearPoll();
    if (!list.value.some(driver => driver.status === 'INSTALLING')) return;
    pollTimer = setTimeout(async () => {
      await fetchList();
      schedulePoll();
    }, 1500);
  };

  const fetchList = async () => {
    if (list.value.length === 0) loading.value = true;
    error.value = false;
    try {
      list.value = await getJdbcDrivers();
    } catch {
      error.value = true;
    } finally {
      loading.value = false;
      schedulePoll();
    }
  };

  const deleteDisabled = (driver: JdbcDriver) =>
    driver.id < 0 || driver.status === 'INSTALLING' || (driver.usageCount ?? 0) > 0;

  const deleteDisabledReason = (driver: JdbcDriver) => {
    if (driver.id < 0) return t('datasource.driver.deleteDisabledBuiltin');
    if (driver.status === 'INSTALLING') return t('datasource.driver.deleteDisabledInstalling');
    if ((driver.usageCount ?? 0) > 0) {
      return t('datasource.driver.deleteDisabledInUse', { count: driver.usageCount });
    }
    return '';
  };

  const handleDelete = async (driver: JdbcDriver) => {
    try {
      await ElMessageBox.confirm(
        t('datasource.driver.deleteConfirm', { name: driver.name }),
        t('common.tip'),
        {
          confirmButtonText: t('common.confirm'),
          cancelButtonText: t('common.cancel'),
          type: 'warning',
        },
      );
      await deleteJdbcDriver(driver.id);
      ElMessage.success(t('common.deleteSuccess'));
      await fetchList();
    } catch {
      // 用户取消或错误已由统一拦截器处理。
    }
  };

  const openMaven = () => {
    selectedPending.value = undefined;
    mavenVisible.value = true;
  };

  const openUpload = () => {
    selectedPending.value = undefined;
    uploadVisible.value = true;
  };

  const openConfirm = (driver: JdbcDriver) => {
    selectedPending.value = driver;
    if (driver.sourceType === 'UPLOAD') {
      uploadVisible.value = true;
    } else {
      mavenVisible.value = true;
    }
  };

  const handleSaved = async () => {
    selectedPending.value = undefined;
    await fetchList();
  };

  const statusTagType = (status: JdbcDriver['status']) => {
    if (status === 'READY') return 'success';
    if (status === 'PENDING_CONFIRM') return 'warning';
    if (status === 'INSTALLING') return 'info';
    return 'danger';
  };

  const loadRuntimeExtension = async () => {
    try {
      runtimeExtensionEnabled.value = await getJdbcDriverRuntimeExtension();
    } catch {
      runtimeExtensionEnabled.value = false;
    } finally {
      runtimeExtensionLoaded.value = true;
    }
  };

  const errorLabel = (driver: JdbcDriver) =>
    translateErrorCode(driver.errorCode) ??
    driver.errorMessage ??
    t('datasource.driver.installFailed');

  const formatSize = (bytes?: number) => {
    if (!bytes || bytes <= 0) return '0 B';
    const units = ['KiB', 'MiB', 'GiB', 'TiB'];
    let value = bytes;
    let unit = '';
    for (const current of units) {
      if (value < 1024) break;
      value /= 1024;
      unit = current;
    }
    if (!unit) return `${bytes} B`;
    const digits = value >= 10 ? 1 : 2;
    return `${Number(value.toFixed(digits))} ${unit}`;
  };

  onMounted(() => {
    void fetchList();
    void loadRuntimeExtension();
  });
  onBeforeUnmount(clearPoll);
</script>

<template>
  <div>
    <div class="page-header">
      <h2 class="page-title">{{ t('datasource.driver.title') }}</h2>
      <div>
        <el-button @click="router.push('/data-source')">
          {{ t('datasource.driver.backToDatasource') }}
        </el-button>
        <el-button
          v-if="runtimeExtensionEnabled"
          v-permission="'data:jdbc-driver:upload'"
          @click="openUpload"
        >
          {{ t('datasource.driver.upload') }}
        </el-button>
        <el-button
          v-if="runtimeExtensionEnabled"
          v-permission="'data:jdbc-driver:manage'"
          type="primary"
          @click="openMaven"
        >
          {{ t('datasource.driver.add') }}
        </el-button>
      </div>
    </div>
    <el-alert
      v-if="runtimeExtensionLoaded"
      :type="runtimeExtensionEnabled ? 'info' : 'warning'"
      :closable="false"
      show-icon
      :title="
        t(
          runtimeExtensionEnabled
            ? 'datasource.driver.managementTipTitle'
            : 'datasource.driver.runtimeExtensionDisabledTitle',
        )
      "
      :description="
        t(
          runtimeExtensionEnabled
            ? 'datasource.driver.managementTipDescription'
            : 'datasource.driver.runtimeExtensionDisabledDescription',
        )
      "
      class="driver-tip"
    />
    <el-table v-loading="loading" :data="list" style="width: 100%">
      <el-table-column :label="t('datasource.driver.columns.source')" width="100">
        <template #default="{ row }">
          <el-tag v-if="row.id < 0" type="info" size="small">
            {{ t('datasource.driver.source.BUILTIN') }}
          </el-tag>
          <el-tag v-else-if="row.sourceType === 'UPLOAD'" type="warning" size="small">
            {{ t('datasource.driver.source.UPLOAD') }}
          </el-tag>
          <el-tag v-else type="info" size="small">
            {{ t('datasource.driver.source.MAVEN') }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column :label="t('datasource.driver.columns.name')" min-width="150">
        <template #default="{ row }">
          {{ row.id < 0 ? t('datasource.driver.builtinName', { name: row.name }) : row.name }}
        </template>
      </el-table-column>
      <el-table-column :label="t('datasource.driver.columns.coordinates')" min-width="260">
        <template #default="{ row }">
          <span v-if="row.sourceType === 'UPLOAD'">{{ row.originalFileName || '-' }}</span>
          <span v-else>{{ row.groupId }}:{{ row.artifactId }}:{{ row.version }}</span>
        </template>
      </el-table-column>
      <el-table-column
        prop="driverClassName"
        :label="t('datasource.driver.columns.driverClass')"
        min-width="240"
      />
      <el-table-column :label="t('datasource.driver.columns.status')" width="190">
        <template #default="{ row }">
          <el-tooltip v-if="row.status === 'FAILED'" :content="errorLabel(row)" placement="top">
            <el-tag :type="statusTagType(row.status)">
              {{ t(`datasource.driver.status.${row.status}`) }}
            </el-tag>
          </el-tooltip>
          <el-tag v-else :type="statusTagType(row.status)">
            {{ t(`datasource.driver.status.${row.status}`) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column
        prop="description"
        :label="t('datasource.driver.columns.description')"
        min-width="180"
        show-overflow-tooltip
      />
      <el-table-column :label="t('datasource.driver.columns.size')" width="120">
        <template #default="{ row }">
          {{ formatSize(row.sizeBytes) }}
        </template>
      </el-table-column>
      <el-table-column :label="t('datasource.driver.columns.usageCount')" width="130">
        <template #default="{ row }">
          {{ row.usageCount ?? 0 }}
        </template>
      </el-table-column>
      <el-table-column :label="t('common.actions')" width="240" fixed="right">
        <template #default="{ row }">
          <el-button
            v-if="runtimeExtensionEnabled && row.id >= 0 && row.status === 'PENDING_CONFIRM'"
            v-permission="'data:jdbc-driver:manage'"
            type="primary"
            link
            @click="openConfirm(row)"
          >
            {{ t('datasource.driver.confirm') }}
          </el-button>
          <el-button
            v-permission="'data:jdbc-driver:manage'"
            type="danger"
            link
            :disabled="deleteDisabled(row)"
            :title="deleteDisabledReason(row)"
            @click="handleDelete(row)"
          >
            {{ t('common.delete') }}
          </el-button>
        </template>
      </el-table-column>
    </el-table>
    <div v-if="error" class="error-tip">
      {{ t('datasource.loadFailed') }}
      <el-button type="primary" link @click="fetchList">{{ t('datasource.clickRetry') }}</el-button>
    </div>
    <JdbcDriverMavenDialog
      v-if="mavenVisible"
      v-model="mavenVisible"
      :driver="selectedPending"
      @saved="handleSaved"
    />
    <JdbcDriverUploadDialog
      v-if="uploadVisible"
      v-model="uploadVisible"
      :driver="selectedPending"
      @saved="handleSaved"
    />
  </div>
</template>

<style scoped>
  .driver-tip {
    margin-bottom: 16px;
  }

  .error-tip {
    text-align: center;
    padding: 16px 0;
    color: var(--app-accent);
    font-size: 14px;
  }
</style>
