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
  import { computed, reactive, ref, toRaw, watch } from 'vue';
  import { useI18n } from 'vue-i18n';
  import { ElMessage } from 'element-plus';
  import { useUserStore } from '@/stores/user';
  import {
    CSV_COLUMN_TYPES,
    confirmCsv,
    previewCsv,
    repreviewCsv,
    type CsvImport,
    type CsvImportConfirm,
  } from '@/api/csvImport';

  const visible = defineModel<boolean>({ required: true });
  const props = defineProps<{ initial?: CsvImport }>();
  const emit = defineEmits<{ imported: [] }>();
  const user = useUserStore();
  const { t } = useI18n();
  const options = reactive({ encoding: 'UTF-8', delimiter: ',', header: true, emptyAsNull: true });
  const form = reactive<CsvImportConfirm>({ displayName: '', description: '', columns: [] });
  const file = ref<File>();
  const task = ref<CsvImport>();
  const busy = ref(false);
  let previewRequest = 0;
  const previewOptions = ref('');
  const changed = computed(() => previewOptions.value !== JSON.stringify(options));
  const canConfirm = computed(
    () => user.hasPermission('data:csv:import') && user.hasPermission('semantic:table:sync'),
  );

  watch(visible, async open => {
    // Closing/reopening invalidates responses from the previous dialog session.
    previewRequest++;
    busy.value = false;
    if (!open) return;
    file.value = undefined;
    task.value = props.initial;
    Object.assign(form, {
      displayName: props.initial?.displayName ?? '',
      description: props.initial?.description ?? '',
      // Keep nested form edits local even if re-preview fails.
      columns: props.initial ? window.structuredClone(toRaw(props.initial.columns)) : [],
    });
    previewOptions.value = '';
    Object.assign(
      options,
      props.initial?.options ?? {
        encoding: 'UTF-8',
        delimiter: ',',
        header: true,
        emptyAsNull: true,
      },
    );
    if (props.initial) await preview();
  });

  function chooseFile(event: Event) {
    if (!(event.target instanceof window.HTMLInputElement)) return;
    previewRequest++;
    file.value = event.target.files?.[0];
    task.value = undefined;
    Object.assign(form, { displayName: '', description: '', columns: [] });
    previewOptions.value = '';
  }

  async function preview() {
    if (!task.value && !file.value) {
      ElMessage.warning(t('datasource.csvUpload.selectFileFirst'));
      return;
    }
    if (file.value && file.value.size > 50 * 1024 * 1024) {
      ElMessage.warning(t('datasource.csvUpload.fileTooLarge'));
      return;
    }
    const requestId = ++previewRequest;
    const parseOptions = { ...options };
    busy.value = true;
    try {
      const result = task.value
        ? await repreviewCsv(task.value.id, parseOptions)
        : await previewCsv(file.value!, parseOptions);
      if (requestId !== previewRequest || !visible.value) return;
      if (!task.value) {
        form.displayName = result.displayName;
        form.description = result.description;
      }
      form.columns = window.structuredClone(result.columns);
      task.value = result;
      previewOptions.value = JSON.stringify(parseOptions);
    } catch {
      // The request interceptor displays the error.
    } finally {
      if (requestId === previewRequest) busy.value = false;
    }
  }

  async function confirm() {
    if (!task.value || changed.value) return;
    if (!form.displayName.trim() || form.columns.some(column => !column.name.trim())) {
      ElMessage.warning(t('datasource.csvUpload.fillNames'));
      return;
    }
    const requestId = previewRequest;
    busy.value = true;
    try {
      await confirmCsv(task.value.id, form);
      emit('imported');
      if (requestId !== previewRequest || !visible.value) return;
      ElMessage.success(t('datasource.csvUpload.submitted'));
      visible.value = false;
    } catch {
      // The request interceptor displays the error.
    } finally {
      if (requestId === previewRequest) busy.value = false;
    }
  }
</script>

<template>
  <el-dialog
    v-model="visible"
    :title="t('datasource.csv.import')"
    width="min(1100px, 95vw)"
    :close-on-click-modal="false"
    destroy-on-close
  >
    <el-alert :title="t('datasource.csvUpload.alert')" type="info" :closable="false" />
    <el-form label-width="auto" class="csv-form" :disabled="busy">
      <el-form-item :label="t('datasource.csvUpload.csvFile')">
        <input
          type="file"
          accept=".csv,text/csv"
          :aria-label="t('datasource.csvUpload.chooseFileAria')"
          :disabled="busy"
          @change="chooseFile"
        />
        <span v-if="props.initial && !file">{{ props.initial.originalFilename }}</span>
      </el-form-item>
      <div class="parse-options">
        <el-form-item :label="t('datasource.csvUpload.encoding')">
          <el-select v-model="options.encoding">
            <el-option label="UTF-8" value="UTF-8" />
            <el-option label="GB18030" value="GB18030" />
          </el-select>
        </el-form-item>
        <el-form-item :label="t('datasource.csvUpload.delimiter')">
          <el-select v-model="options.delimiter">
            <el-option :label="t('datasource.csvUpload.delimiterComma')" value="," />
            <el-option :label="t('datasource.csvUpload.delimiterSemicolon')" value=";" />
            <el-option :label="t('datasource.csvUpload.delimiterTab')" :value="'\t'" />
          </el-select>
        </el-form-item>
      </div>
      <el-form-item :label="t('datasource.csvUpload.parseOptions')">
        <el-checkbox v-model="options.header">{{ t('datasource.csvUpload.header') }}</el-checkbox>
        <el-checkbox v-model="options.emptyAsNull">
          {{ t('datasource.csvUpload.emptyAsNull') }}
        </el-checkbox>
        <el-button :loading="busy" @click="preview">
          {{ task ? t('datasource.csvUpload.repreview') : t('datasource.csvUpload.uploadPreview') }}
        </el-button>
      </el-form-item>
      <template v-if="task">
        <el-alert
          v-if="changed"
          :title="t('datasource.csvUpload.optionsChanged')"
          type="warning"
          :closable="false"
        />
        <el-form-item :label="t('datasource.csvUpload.displayName')">
          <el-input v-model="form.displayName" :maxlength="200" />
        </el-form-item>
        <el-form-item :label="t('datasource.csvUpload.description')">
          <el-input v-model="form.description" type="textarea" :maxlength="400" />
        </el-form-item>
        <p>{{ t('datasource.csvUpload.inferHint') }}</p>
        <el-table :data="form.columns" max-height="300">
          <el-table-column :label="t('datasource.csvUpload.columnName')" min-width="150">
            <template #default="{ row }"><el-input v-model="row.name" :maxlength="200" /></template>
          </el-table-column>
          <el-table-column :label="t('common.type')" width="150">
            <template #default="{ row }">
              <el-select v-model="row.type">
                <el-option
                  v-for="type in CSV_COLUMN_TYPES"
                  :key="type"
                  :value="type"
                  :label="type"
                />
              </el-select>
            </template>
          </el-table-column>
          <el-table-column :label="t('datasource.csvUpload.lengthPrecision')" min-width="210">
            <template #default="{ row }">
              <el-input-number
                v-if="row.type === 'VARCHAR'"
                v-model="row.length"
                :min="1"
                :max="4000"
              />
              <template v-if="row.type === 'DECIMAL'">
                <el-input-number
                  v-model="row.precision"
                  :aria-label="t('datasource.csvUpload.precisionAria')"
                  :min="1"
                  :max="65"
                  controls-position="right"
                  class="decimal-input"
                />
                <el-input-number
                  v-model="row.scale"
                  :aria-label="t('datasource.csvUpload.scaleAria')"
                  :min="0"
                  :max="Math.min(30, row.precision)"
                  controls-position="right"
                  class="decimal-input"
                />
              </template>
            </template>
          </el-table-column>
        </el-table>
        <p>{{ t('datasource.csvUpload.previewHint') }}</p>
        <el-table :data="task.preview" max-height="240">
          <el-table-column
            v-for="column in form.columns"
            :key="column.index"
            :label="column.name"
            :prop="String(column.index)"
            min-width="140"
            show-overflow-tooltip
          />
        </el-table>
      </template>
    </el-form>
    <template #footer>
      <el-button :disabled="busy" @click="visible = false">{{ t('common.close') }}</el-button>
      <el-button
        type="primary"
        :disabled="!task || changed || !canConfirm"
        :loading="busy"
        @click="confirm"
      >
        {{ t('datasource.csvUpload.confirmImport') }}
      </el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
  .csv-form {
    margin-top: 20px;
  }
  .parse-options {
    display: flex;
    gap: 24px;
  }
  .parse-options .el-select {
    width: 150px;
  }
  .decimal-input {
    width: 95px;
    margin-right: 8px;
  }
</style>
