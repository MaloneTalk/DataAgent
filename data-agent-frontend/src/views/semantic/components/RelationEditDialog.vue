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
  import { computed, ref } from 'vue';
  import { useI18n } from 'vue-i18n';
  import type { FormInstance, FormRules } from 'element-plus';
  import type {
    LogicalTableRelationResponse,
    RelationWorkspaceColumnResponse,
  } from '@/api/semantic';
  import { getLogicalRelationTypeOptions } from '../utils';
  import type { RelationForm, TableNodeLayout } from '../types';

  const { t, locale } = useI18n();

  const props = defineProps<{
    visible: boolean;
    loading: boolean;
    relation: LogicalTableRelationResponse | null;
    form: RelationForm;
    nodes: TableNodeLayout[];
    sourceColumns: RelationWorkspaceColumnResponse[];
    targetColumns: RelationWorkspaceColumnResponse[];
    fieldErrors: Record<string, string>;
  }>();

  const emit = defineEmits<{
    (event: 'update:visible', value: boolean): void;
    (event: 'update:form', value: RelationForm): void;
    (event: 'source-table-change', tableName: string): void;
    (event: 'target-table-change', tableName: string): void;
    (event: 'submit'): void;
    (event: 'close'): void;
  }>();

  const formRef = ref<FormInstance>();

  const rules = computed<FormRules<RelationForm>>(() => ({
    sourceTableName: [
      { required: true, message: t('semantic.relation.sourceTableRequired'), trigger: 'change' },
    ],
    sourceColumnNames: [
      { required: true, message: t('semantic.relation.sourceColumnRequired'), trigger: 'change' },
    ],
    targetTableName: [
      { required: true, message: t('semantic.relation.targetTableRequired'), trigger: 'change' },
    ],
    targetColumnNames: [
      { required: true, message: t('semantic.relation.targetColumnRequired'), trigger: 'change' },
    ],
    relationType: [
      { required: true, message: t('semantic.relation.relationTypeRequired'), trigger: 'change' },
    ],
  }));

  const title = computed(() =>
    props.relation ? t('semantic.relation.editTitle') : t('semantic.relation.createTitle'),
  );
  const relationTypeOptions = computed(() => {
    void locale.value;
    return getLogicalRelationTypeOptions();
  });
  const columnPairs = computed(() =>
    Array.from(
      {
        length: Math.max(props.form.sourceColumnNames.length, props.form.targetColumnNames.length),
      },
      (_, index) => ({
        source: props.form.sourceColumnNames[index],
        target: props.form.targetColumnNames[index],
      }),
    ),
  );

  function updateForm<K extends keyof RelationForm>(field: K, value: RelationForm[K]) {
    emit('update:form', { ...props.form, [field]: value });
  }

  const handleClose = () => {
    emit('update:visible', false);
    emit('close');
  };

  const handleSubmit = async () => {
    if (!formRef.value) {
      return;
    }
    const valid = await formRef.value.validate().catch(() => false);
    if (!valid) {
      return;
    }
    emit('submit');
  };
</script>

<template>
  <el-dialog :model-value="visible" :title="title" width="720px" @close="handleClose">
    <el-form ref="formRef" :model="form" :rules="rules" label-width="auto">
      <el-form-item
        :label="t('semantic.relation.sourceTable')"
        prop="sourceTableName"
        :error="fieldErrors.sourceTableName"
      >
        <el-select
          :model-value="form.sourceTableName"
          filterable
          :placeholder="t('semantic.relation.sourceTablePlaceholder')"
          @update:model-value="
            (value: string | number | boolean) => updateForm('sourceTableName', String(value))
          "
          @change="(value: string | number | boolean) => emit('source-table-change', String(value))"
        >
          <el-option
            v-for="node in nodes"
            :key="node.tableName"
            :label="node.tableName"
            :value="node.tableName"
            :disabled="!node.operable"
          />
        </el-select>
      </el-form-item>

      <el-form-item
        :label="t('semantic.relation.sourceColumn')"
        prop="sourceColumnNames"
        :error="fieldErrors.sourceColumnNames"
      >
        <el-select
          :model-value="form.sourceColumnNames"
          multiple
          collapse-tags
          collapse-tags-tooltip
          :placeholder="t('semantic.relation.sourceColumnPlaceholder')"
          @update:model-value="(value: string[]) => updateForm('sourceColumnNames', value)"
        >
          <el-option
            v-for="column in sourceColumns"
            :key="column.columnName"
            :label="`${column.columnName} (${column.typeName || 'UNKNOWN'})`"
            :value="column.columnName"
            :disabled="!column.operable"
          />
        </el-select>
      </el-form-item>

      <el-form-item
        :label="t('semantic.relation.targetTable')"
        prop="targetTableName"
        :error="fieldErrors.targetTableName"
      >
        <el-select
          :model-value="form.targetTableName"
          filterable
          :placeholder="t('semantic.relation.targetTablePlaceholder')"
          @update:model-value="
            (value: string | number | boolean) => updateForm('targetTableName', String(value))
          "
          @change="(value: string | number | boolean) => emit('target-table-change', String(value))"
        >
          <el-option
            v-for="node in nodes"
            :key="node.tableName"
            :label="node.tableName"
            :value="node.tableName"
            :disabled="!node.operable"
          />
        </el-select>
      </el-form-item>

      <el-form-item
        :label="t('semantic.relation.targetColumn')"
        prop="targetColumnNames"
        :error="fieldErrors.targetColumnNames"
      >
        <el-select
          :model-value="form.targetColumnNames"
          multiple
          collapse-tags
          collapse-tags-tooltip
          :placeholder="t('semantic.relation.targetColumnPlaceholder')"
          @update:model-value="(value: string[]) => updateForm('targetColumnNames', value)"
        >
          <el-option
            v-for="column in targetColumns"
            :key="column.columnName"
            :label="`${column.columnName} (${column.typeName || 'UNKNOWN'})`"
            :value="column.columnName"
            :disabled="!column.operable"
          />
        </el-select>
      </el-form-item>

      <el-form-item v-if="columnPairs.length" :label="t('semantic.relation.pairPreview')">
        <div class="column-pair-preview">
          <div v-for="(pair, index) in columnPairs" :key="index">
            <code>
              {{ form.sourceTableName || t('semantic.relation.pairPreviewSourceFallback') }}.{{
                pair.source || t('semantic.relation.pairPreviewFieldFallback')
              }}
              =
              {{ form.targetTableName || t('semantic.relation.pairPreviewTargetFallback') }}.{{
                pair.target || t('semantic.relation.pairPreviewFieldFallback')
              }}
            </code>
          </div>
          <div class="column-pair-hint">{{ t('semantic.relation.pairPreviewHint') }}</div>
        </div>
      </el-form-item>

      <el-form-item
        :label="t('semantic.relation.relationType')"
        prop="relationType"
        :error="fieldErrors.relationType"
      >
        <el-select
          :model-value="form.relationType"
          :placeholder="t('semantic.relation.relationTypePlaceholder')"
          @update:model-value="
            (value: RelationForm['relationType']) => updateForm('relationType', value)
          "
        >
          <el-option
            v-for="option in relationTypeOptions"
            :key="option.value"
            :label="option.label"
            :value="option.value"
          />
        </el-select>
      </el-form-item>

      <el-form-item
        :label="t('semantic.relation.relationRemark')"
        prop="description"
        :error="fieldErrors.description"
      >
        <el-input
          :model-value="form.description"
          type="textarea"
          :rows="3"
          :placeholder="t('semantic.relation.relationRemarkPlaceholder')"
          @update:model-value="(value: string) => updateForm('description', value)"
        />
      </el-form-item>

      <el-form-item
        :label="t('semantic.relation.enabledLabel')"
        prop="enabled"
        :error="fieldErrors.enabled"
      >
        <el-switch
          :model-value="form.enabled"
          @update:model-value="(value: boolean) => updateForm('enabled', value)"
        />
      </el-form-item>
    </el-form>

    <template #footer>
      <el-button @click="handleClose">{{ t('common.cancel') }}</el-button>
      <el-button type="primary" :loading="loading" @click="handleSubmit">
        {{ t('common.save') }}
      </el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
  .column-pair-preview {
    overflow-wrap: anywhere;
  }

  .column-pair-hint {
    color: var(--app-text-muted);
    font-size: 12px;
  }
</style>
