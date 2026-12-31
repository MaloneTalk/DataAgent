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
  import { useUserStore } from '@/stores/user';
  import { uploadJdbcDriver, type JdbcDriver } from '@/api/jdbcDriver';
  import { useJdbcDriverDialog } from '../composables/useJdbcDriverDialog';

  const props = defineProps<{ driver?: JdbcDriver }>();
  const dialogVisible = defineModel<boolean>({ required: true });
  const emit = defineEmits<{ saved: [] }>();
  const { t } = useI18n();
  const userStore = useUserStore();
  const canManage = computed(() => userStore.hasPermission('data:jdbc-driver:manage'));
  const uploadForm = reactive({
    name: '',
    description: '',
  });
  const uploadFile = ref<File>();
  const {
    loading,
    currentDriver,
    selectedDriverClass,
    choosingExisting,
    installError,
    installWarning,
    installing,
    handleDriverStatus,
    handleConfirm,
    handleChooseExisting,
  } = useJdbcDriverDialog({
    driver: props.driver,
    dialogVisible,
    onSaved: () => emit('saved'),
  });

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
      const result = await uploadJdbcDriver({
        file: uploadFile.value,
        name: uploadForm.name.trim() || undefined,
        description: uploadForm.description,
      });
      if (result.status === 'INSTALLING') {
        emit('saved');
      }
      handleDriverStatus(result);
    } catch {
      loading.value = false;
    }
  };
</script>

<template>
  <el-dialog
    v-model="dialogVisible"
    :title="t('datasource.driver.upload')"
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
        @click="handleUploadSubmit"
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

  .upload-input {
    color: var(--app-text-secondary);
  }

  .upload-file-name {
    margin-left: 10px;
    color: var(--app-text-muted);
    font-size: 13px;
  }

  .candidate-list {
    display: flex;
    flex-direction: column;
    gap: 8px;
    align-items: flex-start;
  }
</style>
