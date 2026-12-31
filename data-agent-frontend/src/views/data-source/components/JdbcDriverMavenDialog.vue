<!--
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
 -->

<script setup lang="ts">
  import { ref, reactive, computed } from 'vue';
  import { useI18n } from 'vue-i18n';
  import type { FormInstance, FormRules } from 'element-plus';
  import { useUserStore } from '@/stores/user';
  import { installJdbcDriver, type JdbcDriver } from '@/api/jdbcDriver';
  import { useFieldErrors } from '@/composables/useFieldErrors';
  import { useJdbcDriverDialog } from '../composables/useJdbcDriverDialog';

  const props = defineProps<{ driver?: JdbcDriver }>();
  const dialogVisible = defineModel<boolean>({ required: true });
  const emit = defineEmits<{ saved: [] }>();
  const { t } = useI18n();
  const userStore = useUserStore();
  const canManage = computed(() => userStore.hasPermission('data:jdbc-driver:manage'));
  const formRef = ref<FormInstance>();
  const {
    loading,
    currentDriver,
    selectedDriverClass,
    choosingExisting,
    installError,
    installWarning,
    installing,
    handleInstallResult,
    handleConfirm,
    handleChooseExisting,
  } = useJdbcDriverDialog({
    driver: props.driver,
    dialogVisible,
    onSaved: () => emit('saved'),
  });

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
      const result = await installJdbcDriver({
        coordinates: `${form.groupId.trim()}:${form.artifactId.trim()}:${form.version.trim()}`,
        name: form.name.trim() || undefined,
        description: form.description,
      });
      handleInstallResult(result);
    } catch (error) {
      loading.value = false;
      applyFieldErrors(error);
    }
  };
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
      <el-button v-else-if="!installing" type="primary" :loading="loading" @click="handleSubmit">
        {{ t('common.confirm') }}
      </el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
  .dialog-tip {
    margin-bottom: 16px;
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
