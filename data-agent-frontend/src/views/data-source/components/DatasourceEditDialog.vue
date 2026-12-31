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
  import { ref, reactive, computed, onMounted } from 'vue';
  import { useI18n } from 'vue-i18n';
  import { ElMessage, type FormInstance, type FormRules } from 'element-plus';
  import { createDatasource, updateDatasource, type DatasourceResponse } from '@/api/datasource';
  import { getJdbcDrivers, type JdbcDriver } from '@/api/jdbcDriver';
  import { useFieldErrors } from '@/composables/useFieldErrors';
  const props = defineProps<{ datasource?: DatasourceResponse }>();
  const dialogVisible = defineModel<boolean>({ required: true });
  const emit = defineEmits<{ saved: [] }>();
  const { t } = useI18n();
  const submitLoading = ref(false);
  const isEdit = computed(() => !!props.datasource);
  const hasStoredUrl = computed(() => !!props.datasource?.hasConnectionUrl);
  const clearUrl = ref(false);
  const clearPassword = ref(false);
  const formRef = ref<FormInstance>();
  const form = reactive({
    id: undefined as number | undefined,
    name: '',
    driverId: undefined as number | undefined,
    host: '',
    port: undefined as number | undefined,
    databaseName: '',
    schemaName: '',
    username: '',
    password: '',
    connectionUrl: '',
    description: '',
  });
  const { fieldErrors, clearFieldErrors, applyFieldErrors } = useFieldErrors(form);

  const drivers = ref<JdbcDriver[]>([]);
  const optionsLoading = ref(false);

  onMounted(async () => {
    optionsLoading.value = true;
    try {
      const driverList = await getJdbcDrivers();
      drivers.value = driverList.filter(item => item.status === 'READY');
    } catch {
      // 请求异常由统一拦截器提示。
    } finally {
      optionsLoading.value = false;
    }
  });

  const selectedDriver = computed(() => drivers.value.find(item => item.id === form.driverId));
  const templateCode = computed(() => selectedDriver.value?.templateCode ?? '');
  const usesManualUrl = computed(
    () =>
      form.driverId !== undefined &&
      (templateCode.value === 'custom' || templateCode.value === 'sqlite'),
  );
  const showSchema = computed(() => templateCode.value === 'postgresql');
  const clearingUrl = computed(() => hasStoredUrl.value && !usesManualUrl.value && clearUrl.value);
  const urlPlaceholder = computed(() => {
    if (clearingUrl.value) return t('datasource.placeholders.connectionUrl');
    if (hasStoredUrl.value) return t('datasource.placeholders.keepUrl');
    return usesManualUrl.value
      ? t('datasource.placeholders.connectionUrlRequired')
      : t('datasource.placeholders.connectionUrl');
  });
  const driverLabel = (driver: JdbcDriver) => {
    if (driver.id < 0) {
      return t('datasource.driver.builtinName', { name: driver.name });
    }
    if (driver.sourceType === 'UPLOAD' || !driver.version) {
      return driver.name;
    }
    return `${driver.name} (${driver.version})`;
  };

  const rules = computed<FormRules>(() => ({
    name: [{ required: true, message: t('datasource.validation.nameRequired'), trigger: 'blur' }],
    driverId: [
      { required: true, message: t('datasource.validation.driverRequired'), trigger: 'change' },
    ],
    host: usesManualUrl.value
      ? []
      : [{ required: true, message: t('datasource.validation.hostRequired'), trigger: 'blur' }],
    port: usesManualUrl.value
      ? []
      : [{ required: true, message: t('datasource.validation.portRequired'), trigger: 'blur' }],
    databaseName: usesManualUrl.value
      ? []
      : [
          {
            required: true,
            message: t('datasource.validation.databaseNameRequired'),
            trigger: 'blur',
          },
        ],
    username: usesManualUrl.value
      ? []
      : [
          {
            required: true,
            message: t('datasource.validation.usernameRequired'),
            trigger: 'blur',
          },
        ],
    connectionUrl:
      usesManualUrl.value && !hasStoredUrl.value
        ? [
            {
              required: true,
              whitespace: true,
              message: t('datasource.validation.connectionUrlRequired'),
              trigger: 'blur',
            },
          ]
        : [],
  }));

  if (props.datasource) {
    const row = props.datasource;
    Object.assign(form, {
      id: row.id,
      name: row.name,
      driverId: row.driverId,
      host: row.host,
      port: row.port,
      databaseName: row.databaseName,
      schemaName: row.schemaName ?? '',
      username: row.username,
      password: '',
      connectionUrl: '',
      description: row.description,
    });
  }
  const handleSubmit = async () => {
    if (submitLoading.value || !formRef.value) return;
    clearFieldErrors();
    const valid = await formRef.value.validate().catch(() => false);
    if (!valid) return;

    submitLoading.value = true;
    try {
      if (isEdit.value) {
        await updateDatasource({
          ...form,
          password: clearPassword.value ? undefined : form.password || undefined,
          clearPassword: clearPassword.value,
          connectionUrl: clearingUrl.value ? undefined : form.connectionUrl || undefined,
          clearConnectionUrl: clearingUrl.value,
        });
        ElMessage.success(t('datasource.editSuccess'));
      } else {
        await createDatasource({ ...form });
        ElMessage.success(t('datasource.createSuccess'));
      }
      emit('saved');
      dialogVisible.value = false;
    } catch (error) {
      applyFieldErrors(error);
    } finally {
      submitLoading.value = false;
    }
  };

  const handleCancel = () => {
    dialogVisible.value = false;
  };
</script>

<template>
  <el-dialog
    v-model="dialogVisible"
    :title="isEdit ? t('datasource.editTitle') : t('datasource.createTitle')"
    width="640px"
    :close-on-click-modal="false"
    :close-on-press-escape="!submitLoading"
    :show-close="!submitLoading"
  >
    <el-form
      ref="formRef"
      :model="form"
      :rules="rules"
      :disabled="submitLoading"
      label-width="auto"
    >
      <el-form-item :label="t('datasource.fields.name')" prop="name" :error="fieldErrors.name">
        <el-input v-model="form.name" :placeholder="t('datasource.placeholders.name')" />
      </el-form-item>
      <el-form-item
        :label="t('datasource.fields.driver')"
        prop="driverId"
        :error="fieldErrors.driverId"
      >
        <el-select
          v-model="form.driverId"
          :loading="optionsLoading"
          :placeholder="t('datasource.placeholders.driver')"
        >
          <el-option
            v-for="driver in drivers"
            :key="driver.id"
            :label="driverLabel(driver)"
            :value="driver.id"
          />
        </el-select>
      </el-form-item>
      <el-form-item
        v-if="!usesManualUrl"
        :label="t('datasource.fields.host')"
        prop="host"
        :error="fieldErrors.host"
      >
        <el-input v-model="form.host" :placeholder="t('datasource.placeholders.host')" />
      </el-form-item>
      <el-form-item
        v-if="!usesManualUrl"
        :label="t('datasource.fields.port')"
        prop="port"
        :error="fieldErrors.port"
      >
        <el-input-number
          v-model="form.port"
          :min="1"
          :max="65535"
          :placeholder="t('datasource.placeholders.port')"
        />
      </el-form-item>
      <el-form-item
        v-if="!usesManualUrl"
        :label="t('datasource.fields.databaseName')"
        prop="databaseName"
        :error="fieldErrors.databaseName"
      >
        <el-input
          v-model="form.databaseName"
          :placeholder="t('datasource.placeholders.databaseName')"
        />
      </el-form-item>
      <el-form-item
        v-if="showSchema"
        :label="t('datasource.fields.schemaName')"
        prop="schemaName"
        :error="fieldErrors.schemaName"
      >
        <el-input
          v-model="form.schemaName"
          :placeholder="t('datasource.placeholders.schemaName')"
        />
      </el-form-item>
      <el-form-item
        :label="t('datasource.fields.username')"
        prop="username"
        :error="fieldErrors.username"
      >
        <el-input v-model="form.username" :placeholder="t('datasource.placeholders.username')" />
      </el-form-item>
      <el-form-item
        :label="t('datasource.fields.password')"
        prop="password"
        :error="fieldErrors.password"
      >
        <el-input
          v-model="form.password"
          type="password"
          :disabled="clearPassword"
          :placeholder="
            isEdit && !clearPassword
              ? t('datasource.placeholders.keepPassword')
              : t('datasource.placeholders.password')
          "
          show-password
        />
        <el-checkbox v-if="isEdit" v-model="clearPassword">
          {{ t('datasource.clearPassword') }}
        </el-checkbox>
      </el-form-item>
      <el-form-item
        :label="t('datasource.fields.connectionUrl')"
        prop="connectionUrl"
        :error="fieldErrors.connectionUrl"
      >
        <el-input
          v-model="form.connectionUrl"
          type="password"
          show-password
          autocomplete="new-password"
          :disabled="clearingUrl"
          :placeholder="urlPlaceholder"
        />
        <el-checkbox v-if="hasStoredUrl && !usesManualUrl" v-model="clearUrl">
          {{ t('datasource.clearConnectionUrl') }}
        </el-checkbox>
      </el-form-item>
      <el-form-item
        :label="t('datasource.fields.description')"
        prop="description"
        :error="fieldErrors.description"
      >
        <el-input
          v-model="form.description"
          type="textarea"
          :rows="3"
          :placeholder="t('datasource.placeholders.description')"
        />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button :disabled="submitLoading" @click="handleCancel">
        {{ t('common.cancel') }}
      </el-button>
      <el-button type="primary" :loading="submitLoading" @click="handleSubmit">
        {{ isEdit ? t('common.save') : t('datasource.saveAndTest') }}
      </el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
  .driver-tip {
    margin-bottom: 18px;
  }
</style>
