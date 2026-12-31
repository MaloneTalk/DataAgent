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
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 * limitations under the License.
 -->

<script setup lang="ts">
  import { computed } from 'vue';
  import { useI18n } from 'vue-i18n';
  import {
    canFilter,
    type RowCondition,
    type RowPolicy,
    type TableColumnTypes,
  } from '@/api/sysRole';

  const { t } = useI18n();
  const policy = defineModel<RowPolicy>();
  const props = defineProps<{ columns: TableColumnTypes; complete: boolean; disabled: boolean }>();

  const summary = computed(() => {
    if (!props.complete || policy.value?.mode !== 'FILTERED') return '';
    const parts: string[] = [];
    for (const rule of policy.value.conditions) {
      const operator = t(rule.operator === 'IN' ? 'system.dataScope.in' : 'system.dataScope.eq');
      const value =
        rule.source === 'FIXED'
          ? rule.values.map(v => JSON.stringify(v)).join(', ')
          : t('system.dataScope.currentUser');
      parts.push(`${rule.column} ${operator} ${value}`);
    }
    return parts.join(` ${t('system.dataScope.and')} `);
  });

  function newCondition(): RowCondition {
    return { column: '', operator: 'EQ', source: 'FIXED', values: [''] };
  }

  function selectMode(mode: unknown) {
    if (mode !== 'ALL' && mode !== 'FILTERED') return;
    policy.value = { mode, conditions: mode === 'FILTERED' ? [newCondition()] : [] };
  }

  function changeSource(rule: RowCondition) {
    if (rule.source === 'CURRENT_USER_ID') rule.operator = 'EQ';
    rule.values = rule.source === 'CURRENT_USER_ID' || rule.operator === 'IN' ? [] : [''];
  }
</script>
<template>
  <div class="row-policy">
    <div class="row-mode">
      <span>{{ t('system.dataScope.rows') }}</span>
      <el-radio-group :model-value="policy?.mode" :disabled="disabled" @change="selectMode">
        <el-radio value="ALL">{{ t('system.dataScope.allRows') }}</el-radio>
        <el-radio value="FILTERED">{{ t('system.dataScope.filtered') }}</el-radio>
      </el-radio-group>
    </div>
    <el-alert
      v-if="policy?.mode === 'INVALID'"
      type="warning"
      :closable="false"
      :title="t('system.dataScope.invalidRows')"
    />
    <template v-if="policy?.mode === 'FILTERED'">
      <el-alert
        v-if="
          policy.conditions.some(
            rule => rule.column && !canFilter(columns[rule.column], rule.source),
          )
        "
        type="warning"
        :closable="false"
        :title="t('system.dataScope.invalidField')"
      />
      <p>{{ t('system.dataScope.conditionsHint') }}</p>
      <div v-for="(rule, index) in policy.conditions" :key="index" class="row-condition">
        <el-select
          v-model="rule.column"
          :disabled="disabled"
          :class="{ 'invalid-field': rule.column && !canFilter(columns[rule.column], rule.source) }"
          filterable
          :placeholder="t('system.dataScope.field')"
        >
          <el-option
            v-for="(type, col) in columns"
            :key="col"
            :value="col"
            :label="col"
            :disabled="!canFilter(type, rule.source)"
          />
        </el-select>
        <el-select
          v-model="rule.operator"
          :disabled="disabled || rule.source === 'CURRENT_USER_ID'"
          @change="changeSource(rule)"
        >
          <el-option value="EQ" :label="t('system.dataScope.eq')" />
          <el-option value="IN" :label="t('system.dataScope.in')" />
        </el-select>
        <el-select v-model="rule.source" :disabled="disabled" @change="changeSource(rule)">
          <el-option value="FIXED" :label="t('system.dataScope.fixed')" />
          <el-option
            value="CURRENT_USER_ID"
            :disabled="!!rule.column && columns[rule.column] !== 'INTEGER'"
            :label="t('system.dataScope.currentUser')"
          />
        </el-select>
        <span v-if="rule.source === 'CURRENT_USER_ID'">{{ t('system.dataScope.userHint') }}</span>
        <el-input-tag
          v-else-if="rule.operator === 'IN'"
          v-model="rule.values"
          :disabled="disabled"
          :max="1000"
          :placeholder="t('system.dataScope.multiValue')"
        />
        <el-input
          v-else
          v-model="rule.values[0]"
          :disabled="disabled"
          maxlength="512"
          :placeholder="t('system.dataScope.value')"
        />
        <el-button
          link
          type="danger"
          :disabled="disabled || policy.conditions.length === 1"
          @click="policy.conditions.splice(index, 1)"
        >
          {{ t('system.dataScope.remove') }}
        </el-button>
      </div>
      <el-button
        link
        type="primary"
        :disabled="disabled || policy.conditions.length >= 64"
        @click="policy.conditions.push(newCondition())"
      >
        {{ t('system.dataScope.addCondition') }}
      </el-button>
      <div v-if="summary" class="row-summary">{{ summary }}</div>
    </template>
  </div>
</template>
<style scoped>
  .row-policy {
    margin: 4px 0 4px 24px;
    font-size: 13px;
  }
  .row-mode {
    display: flex;
    align-items: center;
    gap: 16px;
    flex-wrap: wrap;
  }
  .row-policy p,
  .row-condition span {
    color: var(--app-text-muted);
    font-size: 12px;
    margin: 0 0 6px;
  }
  .row-summary {
    margin-top: 4px;
    max-height: 6em;
    overflow: auto;
    overflow-wrap: anywhere;
    white-space: pre-wrap;
  }
  .invalid-field :deep(.el-select__wrapper) {
    box-shadow: 0 0 0 1px var(--el-color-danger) inset;
  }
  .row-condition {
    display: grid;
    grid-template-columns: minmax(0, 1fr) 90px 138px minmax(0, 1.2fr) auto;
    align-items: center;
    gap: 8px;
    margin: 8px 0;
  }
  @media (max-width: 760px) {
    .row-condition {
      grid-template-columns: repeat(2, minmax(0, 1fr));
    }
  }
</style>
