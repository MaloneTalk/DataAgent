<!--
 * Copyright (C) 2026 github.com/MaloneTalk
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
  import { ref, reactive, computed, onBeforeUnmount } from 'vue';
  import { useI18n } from 'vue-i18n';
  import { useUserStore } from '@/stores/user';
  import { ElMessage, type FormInstance, type FormRules } from 'element-plus';
  import {
    confirmJdbcDriverClass,
    getJdbcDriver,
    installJdbcDriver,
    uploadJdbcDriver,
    type JdbcDriver,
  } from '@/api/jdbcDriver';
  import { translateErrorCode } from '@/i18n/errorMessages';
  import { useFieldErrors } from '@/composables/useFieldErrors';

  const props = defineProps<{ driver?: JdbcDriver; initialMode?: 'maven' | 'upload' }>();
  const dialogVisible = defineModel<boolean>({ required: true });
  const emit = defineEmits<{ saved: [] }>();
  const { t } = useI18n();
  const userStore = useUserStore();
  const canManage = computed(() => userStore.hasPermission('data:jdbc-driver:manage'));
  const canUpload = computed(() => userStore.hasPermission('data:jdbc-driver:upload'));
  const mode = ref<'maven' | 'upload'>(props.initialMode ?? 'maven');
  const formRef = ref<FormInstance>();
  const loading = ref(false);
  const currentDriver = ref<JdbcDriver | undefined>(
    props.driver &&
      (props.driver.status === 'PENDING_CONFIRM' || props.driver.status === 'INSTALLING')
      ? props.driver
      : undefined,
  );
  const selectedDriverClass = ref(props.driver?.candidateDriverClasses[0] ?? '');
  const choosingExisting = ref(false);
  const installError = ref('');
  const installWarning = ref('');
  let pollTimer: ReturnType<typeof setTimeout> | undefined;
  const installing = computed(() => currentDriver.value?.status === 'INSTALLING');

  const clearPoll = () => {
    if (pollTimer) {
      clearTimeout(pollTimer);
      pollTimer = undefined;
    }
  };

  const pollDriver = async (id: number) => {
    try {
      const driver = await getJdbcDriver(id);
      if (!dialogVisible.value) {
        clearPoll();
        return;
      }
      handleDriverStatus(driver);
    } catch {
      loading.value = false;
      clearPoll();
    }
  };

  const schedulePoll = (id: number) => {
    clearPoll();
    pollTimer = setTimeout(() => pollDriver(id), 1000);
  };

  const handleDriverStatus = (driver: JdbcDriver) => {
    choosingExisting.value = false;
    currentDriver.value = driver;
    if (driver.status === 'INSTALLING') {
      loading.value = false;
      schedulePoll(driver.id);
      return;
    }
    if (driver.status === 'PENDING_CONFIRM') {
      loading.value = false;
      clearPoll();
      selectedDriverClass.value = driver.candidateDriverClasses[0] ?? '';
      return;
    }
    if (driver.status === 'READY') {
      clearPoll();
      loading.value = false;
      currentDriver.value = undefined;
      ElMessage.success(t('datasource.driver.installSuccess'));
      emit('saved');
      dialogVisible.value = false;
      return;
    }
    clearPoll();
    loading.value = false;
    currentDriver.value = undefined;
    const message =
      translateErrorCode(driver.errorCode) ??
      driver.errorMessage ??
      t('datasource.driver.installFailed');
    installError.value = message;
    ElMessage.error(message);
  };
  const driverPresets = [
    {
      key: 'mysql',
      label: 'MySQL',
      groupId: 'com.mysql',
      artifactId: 'mysql-connector-j',
      version: '9.6.0',
    },
    {
      key: 'postgresql',
      label: 'PostgreSQL',
      groupId: 'org.postgresql',
      artifactId: 'postgresql',
      version: '42.7.10',
    },
    {
      key: 'oracle',
      label: 'Oracle',
      groupId: 'com.oracle.database.jdbc',
      artifactId: 'ojdbc11',
      version: '23.9.0.25.07',
    },
    {
      key: 'clickhouse',
      label: 'ClickHouse',
      groupId: 'com.clickhouse',
      artifactId: 'clickhouse-jdbc',
      version: '0.11.3',
    },
    {
      key: 'sqlserver',
      label: 'SQL Server',
      groupId: 'com.microsoft.sqlserver',
      artifactId: 'mssql-jdbc',
      version: '13.2.1.jre11',
    },
    {
      key: 'dameng',
      label: 'Dameng DM',
      groupId: 'com.dameng',
      artifactId: 'DmJdbcDriver18',
      version: '8.1.3.140',
    },
    {
      key: 'oceanbase',
      label: 'OceanBase',
      groupId: 'com.oceanbase',
      artifactId: 'oceanbase-client',
      version: '2.4.19',
    },
    {
      key: 'sqlite',
      label: 'SQLite',
      groupId: 'org.xerial',
      artifactId: 'sqlite-jdbc',
      version: '3.50.3.0',
    },
  ];
  const form = reactive({
    name: '',
    groupId: '',
    artifactId: '',
    version: '',
    description: '',
  });
  const uploadForm = reactive({
    name: '',
    description: '',
  });
  const uploadFile = ref<File>();
  const selectedPreset = ref('');
  const applyPreset = (key: string) => {
    const preset = driverPresets.find(item => item.key === key);
    if (!preset) return;
    form.groupId = preset.groupId;
    form.artifactId = preset.artifactId;
    form.version = preset.version;
  };
  const { fieldErrors, clearFieldErrors, applyFieldErrors } = useFieldErrors(form);

  const rules = computed<FormRules>(() => ({
    groupId: [
      {
        required: true,
        message: t('datasource.driver.validation.groupIdRequired'),
        trigger: 'blur',
      },
    ],
    artifactId: [
      {
        required: true,
        message: t('datasource.driver.validation.artifactIdRequired'),
        trigger: 'blur',
      },
    ],
    version: [
      {
        required: true,
        message: t('datasource.driver.validation.versionRequired'),
        trigger: 'blur',
      },
    ],
  }));

  const handleSubmit = async () => {
    if (loading.value || !formRef.value) return;
    clearFieldErrors();
    installError.value = '';
    installWarning.value = '';
    const valid = await formRef.value.validate().catch(() => false);
    if (!valid) return;
    loading.value = true;
    try {
      const driver = await installJdbcDriver({
        coordinates: `${form.groupId.trim()}:${form.artifactId.trim()}:${form.version.trim()}`,
        name: form.name.trim() || undefined,
        description: form.description,
      });
      if (driver.status === 'READY' && driver.candidateDriverClasses.length > 1) {
        loading.value = false;
        currentDriver.value = driver;
        choosingExisting.value = true;
        selectedDriverClass.value = '';
        emit('saved');
        return;
      }
      if (driver.status === 'READY') {
        loading.value = false;
        installWarning.value = t('datasource.driver.alreadyInstalled');
        return;
      }
      if (driver.status === 'INSTALLING') {
        emit('saved');
      }
      handleDriverStatus(driver);
    } catch (error) {
      loading.value = false;
      applyFieldErrors(error);
    }
  };

  const handleFileChange = (event: Event) => {
    const input = event.target as { files?: { [index: number]: File } | null } | null;
    uploadFile.value = input?.files?.[0];
  };

  const handleUploadSubmit = async () => {
    if (loading.value || !uploadFile.value) return;
    installError.value = '';
    installWarning.value = '';
    if (
      !uploadFile.value.name.toLowerCase().endsWith('.jar') &&
      !uploadFile.value.name.toLowerCase().endsWith('.zip')
    ) {
      installError.value = t('datasource.driver.validation.fileTypeRequired');
      return;
    }
    loading.value = true;
    try {
      const driver = await uploadJdbcDriver({
        file: uploadFile.value,
        name: uploadForm.name.trim() || undefined,
        description: uploadForm.description,
      });
      if (driver.status === 'INSTALLING') {
        emit('saved');
      }
      handleDriverStatus(driver);
    } catch {
      loading.value = false;
    }
  };

  const handleConfirm = async () => {
    if (loading.value || !currentDriver.value || !selectedDriverClass.value) return;
    loading.value = true;
    try {
      const driver = await confirmJdbcDriverClass(
        currentDriver.value.id,
        selectedDriverClass.value,
      );
      handleDriverStatus(driver);
    } catch {
      loading.value = false;
      // 错误由统一拦截器提示。
    }
  };

  const handleChooseExisting = async () => {
    if (loading.value || !currentDriver.value || !selectedDriverClass.value) return;
    loading.value = true;
    try {
      const driver = await installJdbcDriver({
        coordinates: `${currentDriver.value.groupId}:${currentDriver.value.artifactId}:${currentDriver.value.version}`,
        driverClassName: selectedDriverClass.value,
      });
      if (driver.status === 'READY') {
        loading.value = false;
        choosingExisting.value = false;
        currentDriver.value = undefined;
        installWarning.value = t('datasource.driver.alreadyInstalled');
        return;
      }
      if (driver.status === 'INSTALLING') {
        emit('saved');
      }
      handleDriverStatus(driver);
    } catch {
      loading.value = false;
      // 错误由统一拦截器提示。
    }
  };

  onBeforeUnmount(clearPoll);
  if (props.driver?.status === 'INSTALLING') {
    schedulePoll(props.driver.id);
  }
</script>

<template>
  <el-dialog
    v-model="dialogVisible"
    :title="t('datasource.driver.add')"
    width="720px"
    :close-on-click-modal="false"
    :show-close="!loading"
  >
    <template v-if="installing">
      <el-alert
        type="info"
        :closable="false"
        show-icon
        :title="t('datasource.driver.installingTip')"
        :description="t('datasource.driver.installingDescription')"
        class="dialog-tip"
      />
    </template>
    <template v-else-if="currentDriver">
      <el-alert
        type="warning"
        :closable="false"
        show-icon
        :title="
          choosingExisting
            ? t('datasource.driver.chooseExistingTip')
            : t('datasource.driver.candidateTip')
        "
        class="dialog-tip"
      />
      <el-radio-group
        v-if="currentDriver.candidateDriverClasses.length > 0"
        v-model="selectedDriverClass"
        class="candidate-list"
      >
        <el-radio
          v-for="candidate in currentDriver.candidateDriverClasses"
          :key="candidate"
          :value="candidate"
        >
          {{ candidate }}
        </el-radio>
      </el-radio-group>
      <el-alert
        v-else
        type="error"
        :closable="false"
        show-icon
        :title="t('datasource.driver.noCandidates')"
        class="dialog-tip"
      />
      <el-alert
        v-if="currentDriver.status === 'PENDING_CONFIRM' && !canManage"
        type="error"
        :closable="false"
        show-icon
        :title="t('datasource.driver.confirmPermissionRequired')"
        class="dialog-tip"
      />
    </template>
    <template v-else>
      <el-alert
        v-if="installWarning"
        type="warning"
        :closable="false"
        show-icon
        :title="installWarning"
        class="dialog-tip"
      />
      <el-alert
        v-if="installError"
        type="error"
        :closable="false"
        show-icon
        :title="installError"
        class="dialog-tip"
      />
      <el-radio-group v-if="!props.driver" v-model="mode" class="mode-switch">
        <el-radio-button v-if="canManage" value="maven">
          {{ t('datasource.driver.modes.maven') }}
        </el-radio-button>
        <el-radio-button v-if="canUpload" value="upload">
          {{ t('datasource.driver.modes.upload') }}
        </el-radio-button>
      </el-radio-group>
      <template v-if="mode === 'maven'">
        <el-alert
          type="info"
          :closable="false"
          show-icon
          :title="t('datasource.driver.repositoryTip')"
          :description="t('datasource.driver.repositoryTipDescription')"
          class="dialog-tip"
        />
        <el-form ref="formRef" :model="form" :rules="rules" :disabled="loading" label-width="auto">
          <el-form-item :label="t('datasource.driver.fields.preset')">
            <el-select
              v-model="selectedPreset"
              clearable
              :placeholder="t('datasource.driver.placeholders.preset')"
              @change="applyPreset"
            >
              <el-option
                v-for="preset in driverPresets"
                :key="preset.key"
                :label="preset.label"
                :value="preset.key"
              />
            </el-select>
          </el-form-item>
          <el-form-item :label="t('datasource.driver.fields.name')" prop="name">
            <el-input v-model="form.name" :placeholder="t('datasource.driver.placeholders.name')" />
          </el-form-item>
          <el-form-item :label="t('datasource.driver.fields.coordinates')" required>
            <div class="coordinates-row">
              <el-form-item prop="groupId" :error="fieldErrors.groupId">
                <el-input
                  v-model="form.groupId"
                  :placeholder="t('datasource.driver.placeholders.groupId')"
                />
              </el-form-item>
              <span class="coordinates-separator">:</span>
              <el-form-item prop="artifactId" :error="fieldErrors.artifactId">
                <el-input
                  v-model="form.artifactId"
                  :placeholder="t('datasource.driver.placeholders.artifactId')"
                />
              </el-form-item>
              <span class="coordinates-separator">:</span>
              <el-form-item prop="version" :error="fieldErrors.version">
                <el-input
                  v-model="form.version"
                  :placeholder="t('datasource.driver.placeholders.version')"
                />
              </el-form-item>
            </div>
          </el-form-item>
          <el-form-item :label="t('datasource.fields.description')" prop="description">
            <el-input
              v-model="form.description"
              type="textarea"
              :rows="2"
              :placeholder="t('datasource.placeholders.description')"
            />
          </el-form-item>
        </el-form>
      </template>
      <template v-else>
        <el-alert
          type="info"
          :closable="false"
          show-icon
          :title="t('datasource.driver.uploadTipTitle')"
          :description="t('datasource.driver.uploadTipDescription')"
          class="dialog-tip"
        />
        <el-form :model="uploadForm" :disabled="loading" label-width="auto">
          <el-form-item :label="t('datasource.driver.fields.name')">
            <el-input
              v-model="uploadForm.name"
              :placeholder="t('datasource.driver.placeholders.uploadName')"
            />
          </el-form-item>
          <el-form-item :label="t('datasource.driver.fields.file')" required>
            <input
              type="file"
              accept=".jar,.zip"
              class="upload-input"
              :disabled="loading"
              @change="handleFileChange"
            />
            <span v-if="uploadFile" class="upload-file-name">{{ uploadFile.name }}</span>
          </el-form-item>
          <el-form-item :label="t('datasource.fields.description')">
            <el-input
              v-model="uploadForm.description"
              type="textarea"
              :rows="2"
              :placeholder="t('datasource.placeholders.description')"
            />
          </el-form-item>
        </el-form>
      </template>
    </template>

    <template #footer>
      <el-button :disabled="loading" @click="dialogVisible = false">
        {{ t('common.cancel') }}
      </el-button>
      <el-button
        v-if="choosingExisting"
        type="primary"
        :loading="loading"
        :disabled="!selectedDriverClass"
        @click="handleChooseExisting"
      >
        {{ t('common.confirm') }}
      </el-button>
      <el-button
        v-else-if="currentDriver && currentDriver.status === 'PENDING_CONFIRM'"
        type="primary"
        :loading="loading"
        :disabled="!selectedDriverClass || !canManage"
        @click="handleConfirm"
      >
        {{ t('datasource.driver.confirm') }}
      </el-button>
      <el-button
        v-else-if="!installing"
        type="primary"
        :loading="loading"
        @click="mode === 'upload' ? handleUploadSubmit() : handleSubmit()"
      >
        {{ t('common.confirm') }}
      </el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
  .dialog-tip {
    margin-bottom: 16px;
  }

  .mode-switch {
    margin-bottom: 16px;
  }

  .upload-input {
    color: var(--app-text-secondary);
  }

  .upload-file-name {
    margin-left: 10px;
    color: var(--app-text-muted);
    font-size: 13px;
  }

  .coordinates-row {
    display: flex;
    gap: 8px;
    width: 100%;
    align-items: flex-start;
  }

  .coordinates-row :deep(.el-form-item) {
    flex: 1;
    margin-bottom: 0;
  }

  .coordinates-separator {
    line-height: 32px;
    color: var(--app-text-muted);
  }

  .candidate-list {
    display: flex;
    flex-direction: column;
    gap: 8px;
    align-items: flex-start;
  }
</style>
