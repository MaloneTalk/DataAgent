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
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 -->

<script setup lang="ts">
  import { computed, nextTick, reactive, ref, watch } from 'vue';
  import { useI18n } from 'vue-i18n';
  import { ElMessage, type FormInstance, type FormRules } from 'element-plus';
  import {
    createMetric,
    updateMetric,
    metricCalculationTypeLabels,
    metricValueTypeLabels,
    type MetricCalculationType,
    type MetricDefinitionType,
    type MetricInfo,
    type MetricValueType,
  } from '@/api/metric';
  import MetricSourceTableSelect from './MetricSourceTableSelect.vue';

  const { t } = useI18n();
  const visible = defineModel<boolean>({ required: true });
  const props = defineProps<{ metric: MetricInfo | null; datasourceId: number | undefined }>();
  const emit = defineEmits<{ saved: [] }>();

  const formRef = ref<FormInstance>();
  const submitting = ref(false);
  const form = reactive({
    metricKey: '',
    name: '',
    aliases: '',
    definitionType: 'SQL' as MetricDefinitionType,
    sourceTableId: undefined as number | undefined,
    measureExpr: '',
    filters: '',
    timeField: '',
    calculationType: 'EXPRESSION' as MetricCalculationType,
    valueType: 'NUMBER' as MetricValueType | undefined,
    unit: '',
    resultMultiplier: '1',
    currencyCode: '',
    description: '',
  });

  const rules = computed<FormRules<typeof form>>(() => ({
    metricKey: [
      {
        required: true,
        whitespace: true,
        message: t('metric.validation.metricKeyRequired'),
        trigger: 'blur',
      },
    ],
    name: [
      {
        required: true,
        whitespace: true,
        message: t('metric.validation.nameRequired'),
        trigger: 'blur',
      },
    ],
    calculationType: [
      {
        required: true,
        message: t('metric.validation.calculationTypeRequired'),
        trigger: 'change',
      },
    ],
    measureExpr: [
      { max: 500, message: t('metric.validation.measureExprMax'), trigger: 'blur' },
      {
        required: form.definitionType === 'FORMULA',
        whitespace: form.definitionType === 'FORMULA',
        message: t('metric.validation.measureExprRequired'),
        trigger: 'blur',
      },
    ],
    unit: [
      {
        required: !!form.valueType,
        whitespace: !!form.valueType,
        message: t('metric.validation.unitRequired'),
        trigger: 'blur',
      },
    ],
    resultMultiplier: [
      {
        validator: (_rule, value: string) => {
          const valid =
            /^(?:\d+(?:\.\d*)?|\.\d+)(?:[eE][+-]?\d+)?$/.test(value.trim()) &&
            Number.isFinite(Number(value)) &&
            Number(value) > 0;
          if (!valid) {
            return new Error(t('metric.validation.multiplierPositive'));
          }
          return form.valueType === 'PERCENT' && Number(value) !== 1
            ? new Error(t('metric.validation.percentMultiplierOne'))
            : true;
        },
        trigger: 'blur',
      },
    ],
    currencyCode: [
      {
        required: form.valueType === 'MONEY',
        pattern: /^[A-Za-z]{3}$/,
        transform: (value: string) => value.trim(),
        message: t('metric.validation.currencyCodeMessage'),
        trigger: 'blur',
      },
    ],
  }));

  watch(visible, async open => {
    if (!open) return;
    const metric = props.metric;
    Object.assign(form, {
      metricKey: metric?.metricKey ?? '',
      name: metric?.name ?? '',
      aliases: metric?.aliases ?? '',
      definitionType: metric?.definitionType ?? 'SQL',
      sourceTableId: metric?.sourceTableId ?? undefined,
      measureExpr: metric?.measureExpr ?? '',
      filters: metric?.filters ?? '',
      timeField: metric?.timeField ?? '',
      calculationType: metric?.calculationType ?? 'EXPRESSION',
      valueType: metric ? (metric.valueType ?? undefined) : 'NUMBER',
      unit: metric?.unit ?? '',
      resultMultiplier: metric?.resultMultiplier ?? '1',
      currencyCode: metric?.currencyCode ?? '',
      description: metric?.description ?? '',
    });
    await nextTick();
    formRef.value?.clearValidate();
  });

  const handleValueTypeChange = () => {
    if (form.valueType === 'PERCENT') {
      form.unit = '1';
      form.resultMultiplier = '1';
    } else if (form.unit === '1') {
      form.unit = '';
    }
    if (form.valueType !== 'MONEY') form.currencyCode = '';
    formRef.value?.clearValidate(['unit', 'resultMultiplier', 'currencyCode']);
  };

  const handleDefinitionTypeChange = () => {
    if (form.definitionType === 'FORMULA') form.resultMultiplier = '1';
    formRef.value?.clearValidate(['measureExpr', 'resultMultiplier']);
  };

  const handleSubmit = async () => {
    if (!formRef.value || !(await formRef.value.validate().catch(() => false))) return;
    if (!props.metric && props.datasourceId === undefined) {
      ElMessage.warning(t('metric.form.selectDatasourceFirst'));
      return;
    }
    submitting.value = true;
    try {
      const fields = {
        name: form.name.trim(),
        aliases: form.aliases.trim(),
        definitionType: form.definitionType,
        sourceTableId: form.definitionType === 'SQL' ? (form.sourceTableId ?? null) : null,
        measureExpr: form.measureExpr.trim(),
        filters: form.definitionType === 'SQL' ? form.filters.trim() : '',
        timeField: form.definitionType === 'SQL' ? form.timeField.trim() : '',
        calculationType: form.calculationType,
        valueType: form.valueType,
        unit: form.unit.trim(),
        resultMultiplier: form.resultMultiplier.trim(),
        currencyCode: form.currencyCode.trim(),
        description: form.description.trim(),
      };
      if (props.metric) {
        await updateMetric(props.metric.id, fields);
        ElMessage.success(t('metric.form.updateSuccess'));
      } else if (props.datasourceId !== undefined) {
        await createMetric({
          datasourceId: props.datasourceId,
          metricKey: form.metricKey.trim(),
          ...fields,
        });
        ElMessage.success(t('metric.form.createSuccess'));
      }
      visible.value = false;
      emit('saved');
    } finally {
      submitting.value = false;
    }
  };
</script>

<template>
  <el-dialog
    v-model="visible"
    :title="metric ? t('metric.form.editTitle') : t('metric.form.createTitle')"
    width="680px"
  >
    <el-form
      ref="formRef"
      :model="form"
      :rules="rules"
      :validate-on-rule-change="false"
      label-width="auto"
    >
      <el-form-item :label="t('metric.form.metricKey')" prop="metricKey">
        <el-input
          v-model="form.metricKey"
          :disabled="!!metric"
          :placeholder="t('metric.form.metricKeyPlaceholder')"
        />
      </el-form-item>
      <el-form-item :label="t('metric.form.name')" prop="name">
        <el-input v-model="form.name" :placeholder="t('metric.form.namePlaceholder')" />
      </el-form-item>
      <el-form-item :label="t('metric.form.aliases')">
        <el-input v-model="form.aliases" :placeholder="t('metric.form.aliasesPlaceholder')" />
      </el-form-item>
      <el-form-item :label="t('metric.form.definitionType')">
        <el-radio-group v-model="form.definitionType" @change="handleDefinitionTypeChange">
          <el-radio-button value="SQL">{{ t('metric.form.definitionMode.SQL') }}</el-radio-button>
          <el-radio-button value="FORMULA">
            {{ t('metric.form.definitionMode.FORMULA') }}
          </el-radio-button>
        </el-radio-group>
      </el-form-item>
      <el-form-item v-if="form.definitionType === 'SQL'" :label="t('metric.form.sourceTable')">
        <MetricSourceTableSelect
          v-if="visible"
          v-model="form.sourceTableId"
          :datasource-id="datasourceId"
        />
        <div class="form-hint">{{ t('metric.form.sourceTableHint') }}</div>
      </el-form-item>
      <el-form-item
        :label="
          form.definitionType === 'FORMULA' ? t('metric.form.formula') : t('metric.form.measure')
        "
        prop="measureExpr"
      >
        <el-input
          v-model="form.measureExpr"
          type="textarea"
          :rows="2"
          :placeholder="
            form.definitionType === 'FORMULA'
              ? t('metric.form.formulaPlaceholder')
              : t('metric.form.measurePlaceholder')
          "
        />
        <div v-if="form.definitionType === 'FORMULA'" class="form-hint">
          {{ t('metric.form.formulaHint') }}
        </div>
        <div v-else class="form-hint">
          {{ t('metric.form.measureHint') }}
        </div>
      </el-form-item>
      <el-form-item :label="t('metric.form.calculationType')" prop="calculationType">
        <el-select v-model="form.calculationType">
          <el-option
            v-for="(label, value) in metricCalculationTypeLabels"
            :key="value"
            :label="t(label)"
            :value="value"
          />
        </el-select>
        <div class="form-hint">{{ t('metric.form.calculationTypeHint') }}</div>
      </el-form-item>
      <el-form-item :label="t('metric.form.valueType')" prop="valueType">
        <el-select
          v-model="form.valueType"
          :placeholder="t('metric.form.valueTypePlaceholder')"
          @change="handleValueTypeChange"
        >
          <el-option
            v-for="(label, value) in metricValueTypeLabels"
            :key="value"
            :label="t(label)"
            :value="value"
          />
        </el-select>
      </el-form-item>
      <el-form-item :label="t('metric.form.unit')" prop="unit">
        <el-input
          v-model="form.unit"
          :disabled="form.valueType === 'PERCENT'"
          maxlength="32"
          :placeholder="t('metric.form.unitPlaceholder')"
        />
        <div v-if="form.valueType === 'PERCENT'" class="form-hint">
          {{ t('metric.form.percentUnitHint') }}
        </div>
      </el-form-item>
      <el-form-item :label="t('metric.form.resultMultiplier')" prop="resultMultiplier">
        <el-input
          v-model="form.resultMultiplier"
          :disabled="form.valueType === 'PERCENT' || form.definitionType === 'FORMULA'"
          :placeholder="t('metric.form.resultMultiplierPlaceholder')"
        />
        <div v-if="form.definitionType === 'FORMULA'" class="form-hint">
          {{ t('metric.form.formulaMultiplierHint') }}
        </div>
        <div v-else class="form-hint">
          {{ t('metric.form.multiplierHint') }}
        </div>
      </el-form-item>
      <el-form-item
        v-if="form.valueType === 'MONEY'"
        :label="t('metric.form.currencyCode')"
        prop="currencyCode"
      >
        <el-input
          v-model="form.currencyCode"
          maxlength="3"
          :placeholder="t('metric.form.currencyCodePlaceholder')"
        />
        <div class="form-hint">{{ t('metric.form.currencyCodeHint') }}</div>
      </el-form-item>
      <el-form-item v-if="form.definitionType === 'SQL'" :label="t('metric.form.filters')">
        <el-input v-model="form.filters" :placeholder="t('metric.form.filtersPlaceholder')" />
      </el-form-item>
      <el-form-item v-if="form.definitionType === 'SQL'" :label="t('metric.form.timeField')">
        <el-input v-model="form.timeField" :placeholder="t('metric.form.timeFieldPlaceholder')" />
      </el-form-item>
      <el-form-item :label="t('metric.form.description')">
        <el-input
          v-model="form.description"
          type="textarea"
          :rows="3"
          :placeholder="t('metric.form.descriptionPlaceholder')"
        />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="visible = false">{{ t('common.cancel') }}</el-button>
      <el-button type="primary" :loading="submitting" @click="handleSubmit">
        {{ t('common.save') }}
      </el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
  .form-hint {
    width: 100%;
    margin-top: 4px;
    color: var(--el-text-color-secondary);
    font-size: 12px;
    line-height: 1.5;
  }
</style>
