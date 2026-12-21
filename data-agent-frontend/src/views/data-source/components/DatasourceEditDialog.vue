<!--
 * Copyright (C) 2026 github.com/MaloneTalk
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
  import {
    createDatasource,
    getDatasourceTypes,
    updateDatasource,
    type DatasourceResponse,
    type DataSourceTypeOption,
  } from '@/api/datasource';
  import { getJdbcDrivers, type JdbcDriver } from '@/api/jdbcDriver';
  import { useFieldErrors } from '@/composables/useFieldErrors';
  const props = defineProps<{ datasource?: DatasourceResponse }>();
  const dialogVisible = defineModel<boolean>({ required: true });
  const emit = defineEmits<{ saved: [] }>();
  const { t } = useI18n();
  const submitLoading = ref(false);
  const isEdit = computed(() => !!props.datasource);
  const formRef = ref<FormInstance>();
  const form = reactive({
    id: undefined as number | undefined,
    name: '',
    type: '',
    driverId: undefined as number | undefined,
    host: '',
    port: undefined as number | undefined,
    databaseName: '',
    username: '',
    password: '',
    connectionUrl: '',
    description: '',
  });
  const { fieldErrors, clearFieldErrors, applyFieldErrors } = useFieldErrors(form);

  const dataSourceTypes = ref<DataSourceTypeOption[]>([]);
  const drivers = ref<JdbcDriver[]>([]);
  const optionsLoading = ref(false);

  onMounted(async () => {
    optionsLoading.value = true;
    try {
      const [types, driverList] = await Promise.all([getDatasourceTypes(), getJdbcDrivers()]);
      dataSourceTypes.value = types;
      drivers.value = driverList.filter(item => item.status === 'READY');
    } catch {
      // 请求异常由统一拦截器提示。
    } finally {
      optionsLoading.value = false;
    }
  });

  const isSqlite = computed(() => form.type === 'sqlite');
  const isCustom = computed(() => form.type === 'custom');

  const rules = computed<FormRules>(() => ({
    name: [{ required: true, message: t('datasource.validation.nameRequired'), trigger: 'blur' }],
    type: [{ required: true, message: t('datasource.validation.typeRequired'), trigger: 'change' }],
    driverId: [
      { required: true, message: t('datasource.validation.driverRequired'), trigger: 'change' },
    ],
    host:
      isSqlite.value || isCustom.value
        ? []
        : [{ required: true, message: t('datasource.validation.hostRequired'), trigger: 'blur' }],
    port:
      isSqlite.value || isCustom.value
        ? []
        : [{ required: true, message: t('datasource.validation.portRequired'), trigger: 'blur' }],
    databaseName:
      isSqlite.value || isCustom.value
        ? []
        : [
            {
              required: true,
              message: t('datasource.validation.databaseNameRequired'),
              trigger: 'blur',
            },
          ],
    username:
      isSqlite.value || isCustom.value
        ? []
        : [
            {
              required: true,
              message: t('datasource.validation.usernameRequired'),
              trigger: 'blur',
            },
          ],
    connectionUrl:
      isSqlite.value || isCustom.value
        ? [
            {
              required: true,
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
      type: row.type,
      driverId: row.driverId,
      host: row.host,
      port: row.port,
      databaseName: row.databaseName,
      username: row.username,
      password: '',
      connectionUrl: row.connectionUrl,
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
        await updateDatasource(form);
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
      <el-form-item :label="t('datasource.fields.type')" prop="type" :error="fieldErrors.type">
        <el-select
          v-model="form.type"
          :loading="optionsLoading"
          :placeholder="t('datasource.placeholders.type')"
        >
          <el-option
            v-for="item in dataSourceTypes"
            :key="item.code"
            :label="item.label"
            :value="item.code"
          />
        </el-select>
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
            :label="`${driver.name} (${driver.version})`"
            :value="driver.id"
          />
        </el-select>
      </el-form-item>
      <el-alert
        v-if="!isEdit"
        type="info"
        :closable="false"
        show-icon
        :title="t('datasource.driverTipTitle')"
        :description="t('datasource.driverTipDescription')"
        class="driver-tip"
      />
      <el-form-item
        v-if="!isCustom"
        :label="t('datasource.fields.host')"
        prop="host"
        :error="fieldErrors.host"
      >
        <el-input v-model="form.host" :placeholder="t('datasource.placeholders.host')" />
      </el-form-item>
      <el-form-item
        v-if="!isCustom"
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
        v-if="!isCustom"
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
          :placeholder="t('datasource.placeholders.password')"
          show-password
        />
      </el-form-item>
      <el-alert
        v-if="isSqlite"
        type="info"
        :closable="false"
        show-icon
        :title="t('datasource.sqliteTipTitle')"
        :description="t('datasource.sqliteTipDescription')"
        class="driver-tip"
      />
      <el-form-item
        :label="t('datasource.fields.connectionUrl')"
        prop="connectionUrl"
        :error="fieldErrors.connectionUrl"
      >
        <el-input
          v-model="form.connectionUrl"
          :placeholder="t('datasource.placeholders.connectionUrl')"
        />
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
