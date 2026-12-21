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
  import { ref, reactive, computed } from 'vue';
  import { useI18n } from 'vue-i18n';
  import { ElMessage, type FormInstance, type FormRules } from 'element-plus';
  import { confirmJdbcDriverClass, installJdbcDriver, type JdbcDriver } from '@/api/jdbcDriver';
  import { useFieldErrors } from '@/composables/useFieldErrors';

  const props = defineProps<{ driver?: JdbcDriver }>();
  const dialogVisible = defineModel<boolean>({ required: true });
  const emit = defineEmits<{ saved: [] }>();
  const { t } = useI18n();
  const formRef = ref<FormInstance>();
  const loading = ref(false);
  const pendingDriver = ref<JdbcDriver | undefined>(props.driver);
  const selectedDriverClass = ref(props.driver?.candidateDriverClasses[0] ?? '');
  const form = reactive({
    coordinates: '',
    description: '',
  });
  const { fieldErrors, clearFieldErrors, applyFieldErrors } = useFieldErrors(form);

  const rules = computed<FormRules>(() => ({
    coordinates: [
      {
        required: true,
        message: t('datasource.driver.validation.coordinatesRequired'),
        trigger: 'blur',
      },
    ],
  }));

  const handleSubmit = async () => {
    if (loading.value || !formRef.value) return;
    clearFieldErrors();
    const valid = await formRef.value.validate().catch(() => false);
    if (!valid) return;
    loading.value = true;
    try {
      const driver = await installJdbcDriver({ ...form });
      if (driver.status === 'PENDING_CONFIRM') {
        pendingDriver.value = driver;
        selectedDriverClass.value = driver.candidateDriverClasses[0] ?? '';
        return;
      }
      ElMessage.success(t('datasource.driver.installSuccess'));
      emit('saved');
      dialogVisible.value = false;
    } catch (error) {
      applyFieldErrors(error);
    } finally {
      loading.value = false;
    }
  };

  const handleConfirm = async () => {
    if (loading.value || !pendingDriver.value || !selectedDriverClass.value) return;
    loading.value = true;
    try {
      await confirmJdbcDriverClass(pendingDriver.value.id, selectedDriverClass.value);
      ElMessage.success(t('datasource.driver.installSuccess'));
      emit('saved');
      dialogVisible.value = false;
    } catch {
      // 错误由统一拦截器提示。
    } finally {
      loading.value = false;
    }
  };
</script>

<template>
  <el-dialog
    v-model="dialogVisible"
    :title="t('datasource.driver.add')"
    width="600px"
    :close-on-click-modal="false"
    :show-close="!loading"
  >
    <template v-if="!pendingDriver">
      <el-alert
        type="info"
        :closable="false"
        show-icon
        :title="t('datasource.driver.repositoryTip')"
        class="dialog-tip"
      />
      <el-form ref="formRef" :model="form" :rules="rules" :disabled="loading" label-width="auto">
        <el-form-item
          :label="t('datasource.driver.fields.coordinates')"
          prop="coordinates"
          :error="fieldErrors.coordinates"
        >
          <el-input
            v-model="form.coordinates"
            :placeholder="t('datasource.driver.placeholders.coordinates')"
          />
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
        type="warning"
        :closable="false"
        show-icon
        :title="t('datasource.driver.candidateTip')"
        class="dialog-tip"
      />
      <el-radio-group v-model="selectedDriverClass" class="candidate-list">
        <el-radio
          v-for="candidate in pendingDriver.candidateDriverClasses"
          :key="candidate"
          :value="candidate"
        >
          {{ candidate }}
        </el-radio>
      </el-radio-group>
    </template>
    <template #footer>
      <el-button :disabled="loading" @click="dialogVisible = false">
        {{ t('common.cancel') }}
      </el-button>
      <el-button v-if="pendingDriver" type="primary" :loading="loading" @click="handleConfirm">
        {{ t('datasource.driver.confirm') }}
      </el-button>
      <el-button v-else type="primary" :loading="loading" @click="handleSubmit">
        {{ t('common.confirm') }}
      </el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
  .dialog-tip {
    margin-bottom: 16px;
  }

  .candidate-list {
    display: flex;
    flex-direction: column;
    gap: 8px;
    align-items: flex-start;
  }
</style>
