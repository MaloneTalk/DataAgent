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
 -->
<script setup lang="ts">
  import { CopyDocument } from '@element-plus/icons-vue';
  import { ElMessage } from 'element-plus';
  import { useI18n } from 'vue-i18n';
  import type { AnswerProvenance } from '@/api/agent';
  import type { DataEvidence } from '@/api/evidence';

  defineProps<{ provenance: AnswerProvenance; sqlFeedback: DataEvidence['sqlFeedback'] }>();
  const { t } = useI18n();

  async function copy(text: string | null) {
    if (!text) return;
    try {
      await navigator.clipboard.writeText(text);
    } catch {
      // 非安全上下文可能没有剪贴板 API，保留页面原文供手动复制。
      ElMessage.warning(t('chat.message.copyFailed'));
    }
  }

  function columnsText(columns: AnswerProvenance['tables'][number]['columns']): string {
    const text = columns
      .map(column =>
        column.description
          ? t('chat.provenance.columnWithDescription', {
              name: column.name,
              description: column.description,
            })
          : column.name,
      )
      .join(t('chat.provenance.columnSeparator'));
    return text || t('chat.provenance.columnsUnknown');
  }
</script>

<template>
  <div class="provenance-panel">
    <div class="provenance-panel__summary">
      {{
        t('chat.provenance.summary', {
          count: provenance.sqlExecutions.filter(s => s.status === 'SUCCESS').length,
          status:
            provenance.status === 'COMPLETE'
              ? t('chat.provenance.complete')
              : t('chat.provenance.partial'),
        })
      }}
    </div>
    <div class="provenance-panel__body">
      <section>
        <h4>{{ t('chat.provenance.sectionDatasource') }}</h4>
        <p v-if="!provenance.datasources.length">{{ t('chat.provenance.noQueries') }}</p>
        <p v-for="source in provenance.datasources" :key="source.id">
          {{ source.name || source.id }} ·
          {{ source.databaseName || t('chat.provenance.unnamedDatabase') }}
        </p>
      </section>

      <section>
        <h4>{{ t('chat.provenance.sectionObjects') }}</h4>
        <p v-if="!provenance.tables.length">{{ t('chat.provenance.noObjects') }}</p>
        <div v-for="table in provenance.tables" :key="table.name" class="provenance-panel__item">
          <strong>
            {{ table.domain || t('chat.provenance.unassignedDomain') }} / {{ table.name }}
          </strong>
          <el-tag v-if="table.objectType" size="small">
            {{
              table.objectType === 'VIEW' ? t('chat.provenance.view') : t('chat.provenance.table')
            }}
          </el-tag>
          <span v-if="table.description">· {{ table.description }}</span>
          <div class="provenance-panel__muted">
            {{ t('chat.provenance.columns', { columns: columnsText(table.columns) }) }}
          </div>
        </div>
      </section>

      <section>
        <h4>{{ t('chat.provenance.sectionSql') }}</h4>
        <p v-if="!provenance.sqlExecutions.length">{{ t('common.none') }}</p>
        <div
          v-for="(sql, index) in provenance.sqlExecutions"
          :key="`${index}-${sql.callId}`"
          class="provenance-panel__item"
        >
          <div>
            {{
              sql.status === 'SUCCESS'
                ? t('chat.provenance.sqlSuccess')
                : t('chat.provenance.sqlUnconfirmed')
            }}
            <span v-if="sql.callId" class="provenance-panel__muted">· {{ sql.callId }}</span>
            <span v-if="sql.returnedRows !== null">
              {{ t('chat.provenance.returnedRows', { count: sql.returnedRows }) }}
            </span>
            <span v-if="sql.truncated">{{ t('chat.provenance.truncated') }}</span>
            <button
              v-if="sql.sql"
              type="button"
              class="provenance-panel__copy"
              :title="t('chat.provenance.copySql')"
              :aria-label="t('chat.provenance.copySql')"
              @click="copy(sql.sql)"
            >
              <el-icon><CopyDocument /></el-icon>
            </button>
          </div>
          <pre v-if="sql.sql" class="provenance-panel__sql"><code>{{ sql.sql }}</code></pre>
          <slot
            v-if="sql.callId && sqlFeedback?.[sql.callId]?.vote"
            name="sql-feedback"
            :call-id="sql.callId"
            :feedback="sqlFeedback[sql.callId]"
            :position="index + 1"
          />
          <details
            v-if="sql.executedSql && sql.executedSql !== sql.sql"
            class="provenance-panel__executed"
          >
            <summary>{{ t('chat.provenance.executedSql') }}</summary>
            <div class="provenance-panel__executed-body">
              <button
                type="button"
                class="provenance-panel__copy"
                :title="t('chat.provenance.copySql')"
                :aria-label="t('chat.provenance.copySql')"
                @click="copy(sql.executedSql)"
              >
                <el-icon><CopyDocument /></el-icon>
              </button>
              <pre><code>{{ sql.executedSql }}</code></pre>
            </div>
          </details>
        </div>
      </section>

      <section>
        <h4>{{ t('chat.provenance.sectionMetrics') }}</h4>
        <p v-if="!provenance.metricReferences.length">{{ t('common.none') }}</p>
        <p
          v-for="metric in provenance.metricReferences"
          :key="JSON.stringify([metric.callId, metric.rootKey, metric.key])"
        >
          <strong v-if="metric.stage">
            {{ t('chat.provenance.' + metric.stage) }}
          </strong>
          {{ metric.name }}（{{ metric.key }}）
          <span v-if="metric.rootKey && metric.rootKey !== metric.key">
            {{ t('chat.provenance.dependencyOf', { key: metric.rootKey }) }}
          </span>
          <span v-if="metric.datasourceId">
            {{ t('chat.provenance.metricSource', { id: metric.datasourceId }) }}
          </span>
          <span v-if="metric.definitionHash" :title="metric.definitionHash">
            {{ t('chat.provenance.metricVersion', { hash: metric.definitionHash.slice(0, 12) }) }}
          </span>
          <span v-if="metric.comparison">· {{ t(`chat.provenance.${metric.comparison}`) }}</span>
          <span v-if="metric.measureExpr">· {{ metric.measureExpr }}</span>
          <span v-if="metric.resultMultiplier && metric.resultMultiplier !== '1'">
            × {{ metric.resultMultiplier }}
          </span>
          <span v-if="metric.timeField">
            {{ t('chat.provenance.metricTime', { field: metric.timeField }) }}
          </span>
          <span v-if="metric.filters">
            {{ t('chat.provenance.filters', { filters: metric.filters }) }}
          </span>
          <span
            v-if="metric.stage && metric.stage !== 'RESOLVED' && metric.callId"
            class="provenance-panel__muted"
          >
            · {{ metric.callId }}
          </span>
        </p>
      </section>

      <section>
        <h4>{{ t('chat.provenance.sectionPython') }}</h4>
        <p v-if="!provenance.pythonExecutions.length">{{ t('common.none') }}</p>
        <div
          v-for="python in provenance.pythonExecutions"
          :key="python.callId"
          class="provenance-panel__item"
        >
          <div>
            {{
              python.status === 'SUCCESS'
                ? t('chat.provenance.pythonSuccess')
                : t('chat.provenance.pythonUnconfirmed')
            }}
            <button
              type="button"
              class="provenance-panel__copy"
              :title="t('chat.provenance.copyPython')"
              :aria-label="t('chat.provenance.copyPython')"
              @click="copy(python.code)"
            >
              <el-icon><CopyDocument /></el-icon>
            </button>
          </div>
          <pre>{{ python.code }}</pre>
        </div>
      </section>

      <p v-for="warning in provenance.warnings" :key="warning" class="provenance-panel__warning">
        {{ warning }}
      </p>
    </div>
  </div>
</template>

<style scoped>
  .provenance-panel {
    border: 1px solid var(--app-border);
    border-radius: 8px;
    margin-bottom: 12px;
    font-size: 12px;
  }
  .provenance-panel__summary {
    padding: 10px 16px;
    color: var(--app-text-secondary);
    font-size: 13px;
  }
  .provenance-panel__body {
    padding: 0 16px 12px;
  }
  section {
    border-top: 1px solid var(--app-border);
    padding: 10px 0;
  }
  h4 {
    margin: 0 0 8px;
    font-size: 12px;
  }
  p {
    margin: 5px 0;
  }
  pre {
    white-space: pre-wrap;
    overflow-wrap: anywhere;
    padding: 8px;
    color: var(--app-text-primary);
    background: var(--app-bg-page);
    border-left: 3px solid var(--app-border);
    border-radius: 4px;
  }
  .provenance-panel__sql {
    background: color-mix(in srgb, var(--app-link) 8%, var(--app-bg-page));
    border-left-color: var(--app-link);
  }
  .provenance-panel__executed {
    margin-top: 8px;
    border: 1px solid color-mix(in srgb, var(--el-color-success) 45%, var(--app-border));
    border-radius: 6px;
    background: color-mix(in srgb, var(--el-color-success) 6%, var(--app-bg-card));
  }
  .provenance-panel__executed summary {
    padding: 8px 10px;
    color: var(--el-color-success);
    font-weight: 600;
    cursor: pointer;
  }
  .provenance-panel__executed-body {
    padding: 0 10px 10px;
  }
  .provenance-panel__executed-body .provenance-panel__copy {
    display: block;
    margin: 0 0 2px auto;
    color: var(--el-color-success);
  }
  .provenance-panel__executed-body pre {
    margin: 0;
    background: color-mix(in srgb, var(--el-color-success) 10%, var(--app-bg-page));
    border-left-color: var(--el-color-success);
  }
  .provenance-panel__item {
    margin: 8px 0;
  }
  .provenance-panel__muted {
    color: var(--app-text-muted);
  }
  .provenance-panel__warning {
    color: #b45309;
  }
  .provenance-panel__copy {
    margin-left: 8px;
    padding: 2px;
    border: 0;
    background: none;
    color: var(--app-accent);
    cursor: pointer;
    vertical-align: middle;
  }
</style>
