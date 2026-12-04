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
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 -->

<script setup lang="ts">
  import { computed, ref, watch } from 'vue';
  import {
    getMetricDependencies,
    type MetricDependencyGraph,
    type MetricDependencyNode,
    type MetricInfo,
  } from '@/api/metric';

  const visible = defineModel<boolean>({ required: true });
  const props = defineProps<{ metric: MetricInfo | null }>();
  const graph = ref<MetricDependencyGraph>();
  const loading = ref(false);
  const error = ref('');
  const labels = { SQL: '基础指标', FORMULA: '派生指标', COLUMN: '物理字段' };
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
    return expand(rootId);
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
  <el-drawer v-model="visible" :title="`${metric?.name ?? ''} · 指标拆解`" size="600px">
    <div v-loading="loading">
      <el-alert v-if="error" :title="error" type="error" :closable="false" />
      <template v-if="graph">
        <el-tree
          :data="tree"
          default-expand-all
          :expand-on-click-node="false"
          class="dependency-tree"
        >
          <template #default="{ data }: { data: TreeNode }">
            <div class="dependency-node">
              <div>
                <el-tag size="small" effect="plain">{{ labels[data.type] }}</el-tag>
                {{ data.name }}（{{ data.key }}）
                <span v-if="data.shared">（共享依赖，见上方）</span>
              </div>
              <code v-if="data.expression && !data.shared">{{ data.expression }}</code>
            </div>
          </template>
        </el-tree>
        <h4>被哪些指标引用</h4>
        <p v-if="!graph.usedBy.length">暂无直接引用</p>
        <p v-for="node in graph.usedBy" :key="node.id">{{ node.name }}（{{ node.key }}）</p>
      </template>
    </div>
  </el-drawer>
</template>

<style scoped>
  .dependency-tree {
    margin: 16px 0;
  }
  .dependency-tree :deep(.el-tree-node__content) {
    height: auto;
    align-items: flex-start;
    padding-top: 6px;
    padding-bottom: 6px;
  }
  .dependency-node {
    min-width: 0;
    white-space: normal;
    overflow-wrap: anywhere;
  }
  .dependency-node code {
    display: block;
    margin-top: 4px;
    color: var(--el-text-color-secondary);
  }
</style>
