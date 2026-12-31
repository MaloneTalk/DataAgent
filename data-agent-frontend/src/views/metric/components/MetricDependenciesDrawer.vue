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
  import { computed, ref, watch } from 'vue';
  import { useI18n } from 'vue-i18n';
  import {
    getMetricDependencies,
    type MetricDependencyGraph,
    type MetricDependencyNode,
    type MetricInfo,
  } from '@/api/metric';

  const { t } = useI18n();
  const visible = defineModel<boolean>({ required: true });
  const props = defineProps<{ metric: MetricInfo | null }>();
  const graph = ref<MetricDependencyGraph>();
  const loading = ref(false);
  const error = ref('');
  const labels = computed(() => ({
    SQL: t('metric.dependencies.nodeTypes.SQL'),
    FORMULA: t('metric.dependencies.nodeTypes.FORMULA'),
    COLUMN: t('metric.dependencies.nodeTypes.COLUMN'),
  }));
  const root = computed(() => graph.value?.nodes.find(node => node.id === graph.value?.rootId));
  interface TreeNode extends MetricDependencyNode {
    children: TreeNode[];
    shared: boolean;
  }
  const tree = computed(() => {
    if (!graph.value) return [];
    const { rootId, nodes, edges } = graph.value;
    const expanded = new Set<string>();
    const expand = (id: string): TreeNode[] => {
      const node = nodes.find(item => item.id === id);
      if (!node) return [];
      const shared = expanded.has(id);
      expanded.add(id);
      return [
        {
          ...node,
          shared,
          children: shared
            ? []
            : edges.filter(edge => edge.source === id).flatMap(edge => expand(edge.target)),
        },
      ];
    };
    return expand(rootId)[0]?.children ?? [];
  });

  watch([visible, () => props.metric?.id], async ([open, id], _, onCleanup) => {
    let active = true;
    onCleanup(() => {
      active = false;
    });
    graph.value = undefined;
    error.value = '';
    loading.value = false;
    if (!open || id === undefined) return;
    loading.value = true;
    try {
      const result = await getMetricDependencies(id);
      if (active) graph.value = result;
    } catch (cause) {
      if (active) error.value = (cause as Error).message;
    } finally {
      if (active) loading.value = false;
    }
  });
</script>

<template>
  <el-drawer v-model="visible" :title="t('metric.dependencies.title')" size="min(680px, 100%)">
    <template #header="{ titleId, titleClass }">
      <div class="drawer-heading">
        <h2 :id="titleId" :class="titleClass">{{ t('metric.dependencies.title') }}</h2>
        <p>{{ t('metric.dependencies.subtitle') }}</p>
      </div>
    </template>
    <div v-loading="loading" class="dependency-content">
      <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon />
      <template v-if="graph">
        <section class="metric-summary" :aria-label="t('metric.dependencies.currentMetricAria')">
          <div class="node-heading">
            <h3>{{ root?.name ?? metric?.name }}</h3>
            <el-tag :type="root?.type === 'FORMULA' ? 'primary' : 'info'" size="small">
              {{ labels[root?.type ?? 'SQL'] }}
            </el-tag>
          </div>
          <code class="node-key">{{ root?.key ?? metric?.metricKey }}</code>
          <p v-if="metric?.description" class="metric-description">{{ metric.description }}</p>
          <div v-if="root?.expression" class="expression">
            <span>
              {{
                root.type === 'FORMULA'
                  ? t('metric.dependencies.derivedFormula')
                  : t('metric.dependencies.measureExpression')
              }}
            </span>
            <code>{{ root.expression }}</code>
          </div>
        </section>

        <section aria-labelledby="metric-dependency-heading">
          <div class="section-heading">
            <h3 id="metric-dependency-heading">
              {{ t('metric.dependencies.calculationDependencies') }}
            </h3>
            <span>{{ t('metric.dependencies.directDependencies', { count: tree.length }) }}</span>
          </div>
          <el-tree
            v-if="tree.length"
            :data="tree"
            default-expand-all
            :expand-on-click-node="false"
            class="dependency-tree"
          >
            <template #default="{ data }: { data: TreeNode }">
              <div class="dependency-node">
                <div class="node-heading">
                  <span class="node-name">{{ data.name }}</span>
                  <el-tag :type="data.type === 'FORMULA' ? 'primary' : 'info'" size="small">
                    {{ labels[data.type] }}
                  </el-tag>
                  <span v-if="data.shared" class="shared-label">
                    {{ t('metric.dependencies.sharedDependency') }}
                  </span>
                </div>
                <code v-if="data.key !== data.name" class="node-key">{{ data.key }}</code>
                <code v-if="data.expression && !data.shared" class="node-expression">
                  {{ data.expression }}
                </code>
              </div>
            </template>
          </el-tree>
          <div v-else class="empty-state">
            <p>{{ t('metric.dependencies.noDependencies') }}</p>
            <span v-if="root?.type === 'SQL' && !metric?.sourceTableId">
              {{ t('metric.dependencies.noSourceTableHint') }}
            </span>
          </div>
        </section>

        <section aria-labelledby="metric-reference-heading">
          <div class="section-heading">
            <h3 id="metric-reference-heading">{{ t('metric.dependencies.referencedBy') }}</h3>
            <span>{{ t('metric.dependencies.metricCount', { count: graph.usedBy.length }) }}</span>
          </div>
          <ul v-if="graph.usedBy.length" class="reference-list">
            <li v-for="node in graph.usedBy" :key="node.id" class="dependency-node">
              <span class="node-name">{{ node.name }}</span>
              <code v-if="node.key !== node.name" class="node-key">{{ node.key }}</code>
            </li>
          </ul>
          <p v-else class="empty-state">{{ t('metric.dependencies.noReferences') }}</p>
        </section>
      </template>
    </div>
  </el-drawer>
</template>

<style scoped>
  .drawer-heading h2 {
    margin: 0;
    color: var(--app-text-primary);
    font-size: 18px;
    font-weight: 600;
  }
  .drawer-heading p {
    margin: 6px 0 0;
    color: var(--app-text-secondary);
    font-size: 13px;
  }
  .dependency-content {
    display: grid;
    gap: 28px;
    min-height: 180px;
    align-content: start;
  }
  .metric-summary {
    padding: 20px;
    border: 1px solid var(--app-border);
    border-radius: 10px;
    overflow-wrap: anywhere;
  }
  .node-heading,
  .section-heading {
    display: flex;
    align-items: center;
    flex-wrap: wrap;
    gap: 8px;
  }
  .node-heading h3 {
    margin: 0;
    font-size: 20px;
    font-weight: 600;
  }
  .node-heading .el-tag {
    flex-shrink: 0;
  }
  .metric-description {
    margin: 12px 0 0;
    color: var(--app-text-secondary);
    font-size: 13px;
    line-height: 1.6;
  }
  .expression {
    margin-top: 16px;
    padding: 12px 14px;
    border-radius: 6px;
    background: var(--app-bg-hover);
  }
  .expression span {
    color: var(--app-text-secondary);
    font-size: 12px;
  }
  .expression code {
    display: block;
    margin-top: 6px;
    font-size: 13px;
    line-height: 1.7;
    overflow-wrap: anywhere;
    white-space: pre-wrap;
  }
  .section-heading {
    justify-content: space-between;
    margin-bottom: 12px;
  }
  .section-heading h3 {
    margin: 0;
    font-size: 14px;
    font-weight: 600;
  }
  .section-heading > span,
  .shared-label {
    color: var(--app-text-muted);
    font-size: 12px;
  }
  .dependency-tree {
    background: transparent;
  }
  .dependency-tree :deep(.el-tree-node__content) {
    height: auto;
    align-items: flex-start;
    padding-top: 4px;
    padding-bottom: 4px;
    border-radius: 6px;
  }
  .dependency-tree :deep(.el-tree-node__expand-icon) {
    margin-top: 12px;
  }
  .dependency-node {
    flex: 1;
    min-width: 0;
    padding: 12px 14px;
    border: 1px solid var(--app-border);
    border-radius: 8px;
    background: var(--app-bg-card);
    white-space: normal;
    overflow-wrap: anywhere;
  }
  .node-name {
    color: var(--app-text-primary);
    font-size: 13px;
    font-weight: 500;
  }
  .node-key,
  .node-expression {
    display: block;
    margin-top: 4px;
    color: var(--app-text-secondary);
    font-size: 12px;
    line-height: 1.6;
    overflow-wrap: anywhere;
  }
  .node-expression {
    margin-top: 8px;
    white-space: pre-wrap;
  }
  .reference-list {
    display: grid;
    gap: 8px;
    margin: 0;
    padding: 0;
    list-style: none;
  }
  .empty-state {
    margin: 0;
    padding: 18px;
    border-radius: 8px;
    background: var(--app-bg-hover);
    color: var(--app-text-secondary);
    font-size: 13px;
    line-height: 1.6;
  }
  .empty-state p {
    margin: 0;
  }
  .empty-state span {
    display: block;
    margin-top: 4px;
    color: var(--app-text-muted);
    font-size: 12px;
  }
</style>
